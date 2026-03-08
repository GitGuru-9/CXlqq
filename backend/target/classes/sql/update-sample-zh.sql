USE `pet-codex`;

UPDATE sys_user
SET nickname='超级管理员', security_question='你最喜欢的宠物是什么？', security_answer='狗', city='太原市'
WHERE username='admin';

UPDATE sys_user
SET nickname='演示用户', security_question='你最喜欢的宠物是什么？', security_answer='猫', city='太原市'
WHERE username='demo';

UPDATE pet_profile
SET name='球球', breed='金毛寻回犬', age=2, gender='公', neutered=1,
    vaccine_status='已完成三针疫苗', habit='喜欢户外奔跑', avatar_url=''
WHERE id=1;

UPDATE pet_profile
SET name='奶糖', breed='布偶猫', age=1, gender='母', neutered=0,
    vaccine_status='已完成基础疫苗', habit='黏人安静', avatar_url=''
WHERE id=2;

UPDATE post_dynamic
SET content='今天天气很好，带球球去公园散步啦！', images='', status='APPROVED', like_count=2, comment_count=1
WHERE id=1;

UPDATE post_dynamic
SET content='奶糖第一次洗护，乖得不像话。', images='', status='PENDING', like_count=0, comment_count=0
WHERE id=2;

UPDATE post_comment
SET content='太可爱了，状态真好！', status=1
WHERE id=1;

UPDATE local_service
SET name='爱宠动物医院', type='宠物医院', province='山西省', city='太原市',
    address='解放路18号', phone='0351-1234567', business_hours='09:00-21:00',
    rating=4.80, status=1, description='提供常规诊疗、疫苗接种和急诊服务。'
WHERE id=1;

UPDATE local_service
SET name='尾巴快乐洗护', type='宠物洗护', province='山西省', city='太原市',
    address='迎泽大街16号', phone='0351-2233445', business_hours='10:00-20:00',
    rating=4.60, status=1, description='提供洗澡、修剪和造型服务。'
WHERE id=2;

UPDATE local_service
SET name='安心宠物寄养', type='宠物寄养', province='山西省', city='太原市',
    address='长风街28号', phone='0351-9988776', business_hours='10:00-22:00',
    rating=4.70, status=1, description='提供短期和长期寄养服务，环境安全。'
WHERE id=3;

UPDATE science_article
SET title='幼犬喂养指南', category='喂养知识', tags='幼犬,狗粮,喂养',
    content='幼犬建议少量多餐，保证饮水充足，并选择对应年龄段的狗粮。', status=1, created_by=1
WHERE id=1;

UPDATE science_article
SET title='猫咪疫苗基础', category='健康护理', tags='猫咪,疫苗,健康',
    content='按免疫程序接种并按时加强，出现异常请及时咨询执业兽医。', status=1, created_by=1
WHERE id=2;

UPDATE sensitive_keyword SET keyword='刷屏广告', status=1 WHERE id=1;
UPDATE sensitive_keyword SET keyword='虐待宠物', status=1 WHERE id=2;
UPDATE sensitive_keyword SET keyword='违法交易', status=1 WHERE id=3;