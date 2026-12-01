package com.thatsmine.enums;

public enum CustodyType {
    /** 발견한 자리에 그대로 두고 옴. 주인이 발견 위치에서 직접 찾는다(보관 장소 없음, 반환 신청 없음) */
    LEFT_AT_LOCATION("LEFT_AT_LOCATION", "습득 위치에 그대로 둠"),
    /** 관리 부서·공식 보관 장소에 맡김. 보관 장소를 함께 받는다 */
    HANDED_OVER("HANDED_OVER", "관리 부서에 전달"),
    TEMPORARY("TEMPORARY", "습득자가 임시 보관 중");

    private final String value;
    private final String label;

    CustodyType(String value, String label) {
        this.value = value;
        this.label = label;
    }

    public String getValue() {
        return value;
    }

    public String getLabel() {
        return label;
    }

    public static CustodyType fromValue(String value) {
        for (CustodyType type : CustodyType.values()) {
            if (type.value.equals(value)) {
                return type;
            }
        }
        throw new IllegalArgumentException("올바르지 않은 보관 유형입니다: " + value);
    }
}
