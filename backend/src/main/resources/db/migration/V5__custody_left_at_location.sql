-- 보관 유형 개편: '관리 부서에 전달 예정(PENDING_HANDOVER)'을 없애고
-- '습득 위치에 그대로 둠(LEFT_AT_LOCATION)'을 추가한다. (HANDED_OVER는 '관리 부서에 전달'로 이름만 바뀜)
-- 기존 '전달 예정' 물품은 습득자가 아직 갖고 있던 것이므로 '습득자가 임시 보관 중'으로 옮긴다.
UPDATE found_items SET custody_type = 'TEMPORARY' WHERE custody_type = 'PENDING_HANDOVER';
