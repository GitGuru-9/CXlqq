package com.pet.platform.service.impl;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pet.platform.common.ResultCode;
import com.pet.platform.config.properties.AmapProperties;
import com.pet.platform.dto.service.NearbyPlaceDto;
import com.pet.platform.exception.BizException;
import com.pet.platform.service.AmapService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

@Service
@RequiredArgsConstructor
public class AmapServiceImpl implements AmapService {

    private static final String AMAP_AROUND_API = "https://restapi.amap.com/v3/place/around";
    private static final String AMAP_CONVERT_API = "https://restapi.amap.com/v3/assistant/coordinate/convert";

    private static final Map<String, String> CATEGORY_KEYWORDS = Map.of(
            "ALL", "\u5ba0\u7269\u533b\u9662|\u52a8\u7269\u533b\u9662|\u5ba0\u7269\u5e97|\u5ba0\u7269\u7528\u54c1|\u516c\u56ed",
            "HOSPITAL", "\u5ba0\u7269\u533b\u9662|\u52a8\u7269\u533b\u9662",
            "PARK", "\u516c\u56ed",
            "SHOP", "\u5ba0\u7269\u5e97|\u5ba0\u7269\u7528\u54c1"
    );

    private final AmapProperties amapProperties;
    private final ObjectMapper objectMapper;
    private final RestTemplate restTemplate = new RestTemplate();

    @Override
    public List<NearbyPlaceDto> searchNearby(double lng, double lat, int radius, String category, String coordType) {
        if (!StringUtils.hasText(amapProperties.getWebKey())) {
            throw new BizException(ResultCode.SERVER_ERROR, "高德Web Key未配置");
        }
        if (radius <= 0) {
            radius = 10000;
        }
        radius = Math.min(radius, 50000);

        String categoryKey = normalizeCategory(category);
        String keyword = CATEGORY_KEYWORDS.getOrDefault(categoryKey, CATEGORY_KEYWORDS.get("ALL"));

        double[] converted = maybeConvertToAmap(lng, lat, coordType);
        List<NearbyPlaceDto> list = requestAround(converted[0], converted[1], radius, keyword, categoryKey);
        if (list.isEmpty()) {
            list = requestAroundWithoutSig(converted[0], converted[1], radius, keyword, categoryKey);
        }
        return list.stream()
                .sorted(Comparator.comparingInt(x -> x.getDistance() == null ? Integer.MAX_VALUE : x.getDistance()))
                .toList();
    }

    private double[] maybeConvertToAmap(double lng, double lat, String coordType) {
        String type = StringUtils.hasText(coordType) ? coordType.trim().toLowerCase(Locale.ROOT) : "gcj02";
        if ("gcj02".equals(type)) {
            return new double[]{lng, lat};
        }
        String source = "gps";
        if ("bd09".equals(type) || "baidu".equals(type)) {
            source = "baidu";
        } else if ("mapbar".equals(type)) {
            source = "mapbar";
        }

        Map<String, String> params = new LinkedHashMap<>();
        params.put("key", amapProperties.getWebKey());
        params.put("locations", lng + "," + lat);
        params.put("coordsys", source);
        String url = buildSignedUrl(AMAP_CONVERT_API, params);

        try {
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            String body = response.getBody();
            if (!StringUtils.hasText(body)) {
                return new double[]{lng, lat};
            }
            JsonNode root = objectMapper.readTree(body);
            if (!"1".equals(root.path("status").asText())) {
                return new double[]{lng, lat};
            }
            String locations = root.path("locations").asText("");
            if (!locations.contains(",")) {
                return new double[]{lng, lat};
            }
            String[] arr = locations.split(",");
            if (arr.length != 2) {
                return new double[]{lng, lat};
            }
            return new double[]{Double.parseDouble(arr[0]), Double.parseDouble(arr[1])};
        } catch (Exception ignored) {
            return new double[]{lng, lat};
        }
    }

    private List<NearbyPlaceDto> requestAround(double lng, double lat, int radius, String keyword, String category) {
        Map<String, String> params = new LinkedHashMap<>();
        params.put("key", amapProperties.getWebKey());
        params.put("location", lng + "," + lat);
        params.put("keywords", keyword);
        params.put("radius", String.valueOf(radius));
        params.put("sortrule", "distance");
        params.put("offset", "20");
        params.put("page", "1");
        params.put("extensions", "base");
        String url = buildSignedUrl(AMAP_AROUND_API, params);

        ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
        String body = response.getBody();
        if (!StringUtils.hasText(body)) {
            return List.of();
        }

        try {
            JsonNode root = objectMapper.readTree(body);
            if (!"1".equals(root.path("status").asText())) {
                String info = root.path("info").asText("高德地图查询失败");
                String infocode = root.path("infocode").asText("");
                if ("CUQPS_HAS_EXCEEDED_THE_LIMIT".equalsIgnoreCase(info)) {
                    throw new BizException(ResultCode.BAD_REQUEST, "高德查询频率超限，请稍后重试");
                }
                throw new BizException(ResultCode.BAD_REQUEST,
                        info + (StringUtils.hasText(infocode) ? ("(" + infocode + ")") : ""));
            }

            JsonNode pois = root.path("pois");
            if (!pois.isArray() || pois.isEmpty()) {
                return List.of();
            }

            List<NearbyPlaceDto> list = new ArrayList<>();
            for (JsonNode poi : pois) {
                NearbyPlaceDto dto = new NearbyPlaceDto();
                dto.setId(poi.path("id").asText());
                dto.setName(poi.path("name").asText());
                dto.setAddress(poi.path("address").asText());
                dto.setType(poi.path("type").asText());
                dto.setCategory(category);
                dto.setLocation(poi.path("location").asText());
                dto.setDistance(parseInt(poi.path("distance").asText()));
                fillLngLat(dto);
                list.add(dto);
            }
            return list;
        } catch (BizException e) {
            throw e;
        } catch (Exception e) {
            throw new BizException(ResultCode.SERVER_ERROR, "解析高德数据失败");
        }
    }

    private List<NearbyPlaceDto> requestAroundWithoutSig(double lng, double lat, int radius, String keyword, String category) {
        try {
            UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(AMAP_AROUND_API)
                    .queryParam("key", amapProperties.getWebKey())
                    .queryParam("location", lng + "," + lat)
                    .queryParam("keywords", keyword)
                    .queryParam("radius", radius)
                    .queryParam("sortrule", "distance")
                    .queryParam("offset", 20)
                    .queryParam("page", 1)
                    .queryParam("extensions", "base");
            String url = builder.encode().build().toUriString();
            ResponseEntity<String> response = restTemplate.getForEntity(url, String.class);
            String body = response.getBody();
            if (!StringUtils.hasText(body)) {
                return List.of();
            }
            JsonNode root = objectMapper.readTree(body);
            if (!"1".equals(root.path("status").asText())) {
                return List.of();
            }
            JsonNode pois = root.path("pois");
            if (!pois.isArray() || pois.isEmpty()) {
                return List.of();
            }
            List<NearbyPlaceDto> list = new ArrayList<>();
            for (JsonNode poi : pois) {
                NearbyPlaceDto dto = new NearbyPlaceDto();
                dto.setId(poi.path("id").asText());
                dto.setName(poi.path("name").asText());
                dto.setAddress(poi.path("address").asText());
                dto.setType(poi.path("type").asText());
                dto.setCategory(category);
                dto.setLocation(poi.path("location").asText());
                dto.setDistance(parseInt(poi.path("distance").asText()));
                fillLngLat(dto);
                list.add(dto);
            }
            return list;
        } catch (Exception e) {
            return List.of();
        }
    }

    private static String normalizeCategory(String category) {
        if (!StringUtils.hasText(category)) {
            return "ALL";
        }
        String value = category.trim().toUpperCase(Locale.ROOT);
        return CATEGORY_KEYWORDS.containsKey(value) ? value : "ALL";
    }

    private static Integer parseInt(String value) {
        try {
            return Integer.parseInt(value);
        } catch (Exception e) {
            return null;
        }
    }

    private static void fillLngLat(NearbyPlaceDto dto) {
        if (!StringUtils.hasText(dto.getLocation()) || !dto.getLocation().contains(",")) {
            return;
        }
        String[] arr = dto.getLocation().split(",");
        if (arr.length != 2) {
            return;
        }
        try {
            dto.setLng(Double.parseDouble(arr[0]));
            dto.setLat(Double.parseDouble(arr[1]));
        } catch (Exception ignored) {
        }
    }

    private String buildSignedUrl(String baseUrl, Map<String, String> params) {
        Map<String, String> working = new LinkedHashMap<>(params);
        if (StringUtils.hasText(amapProperties.getSecurityKey())) {
            String sig = signParams(working, amapProperties.getSecurityKey());
            if (StringUtils.hasText(sig)) {
                working.put("sig", sig);
            }
        }
        UriComponentsBuilder builder = UriComponentsBuilder.fromHttpUrl(baseUrl);
        for (Map.Entry<String, String> entry : working.entrySet()) {
            builder.queryParam(entry.getKey(), entry.getValue());
        }
        return builder.encode().build().toUriString();
    }

    private static String signParams(Map<String, String> params, String securityKey) {
        try {
            TreeMap<String, String> sorted = new TreeMap<>(params);
            StringBuilder sb = new StringBuilder();
            boolean first = true;
            for (Map.Entry<String, String> entry : sorted.entrySet()) {
                if (!StringUtils.hasText(entry.getValue())) {
                    continue;
                }
                if (!first) {
                    sb.append("&");
                }
                sb.append(entry.getKey()).append("=").append(entry.getValue());
                first = false;
            }
            sb.append(securityKey);

            MessageDigest md5 = MessageDigest.getInstance("MD5");
            byte[] digest = md5.digest(sb.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder();
            for (byte b : digest) {
                String h = Integer.toHexString(b & 0xff);
                if (h.length() == 1) {
                    hex.append('0');
                }
                hex.append(h);
            }
            return hex.toString();
        } catch (Exception e) {
            return null;
        }
    }
}
