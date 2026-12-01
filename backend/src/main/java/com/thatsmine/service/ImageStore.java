package com.thatsmine.service;

import java.io.IOException;
import java.util.List;

/**
 * 검사를 마친 사진 파일을 실제로 보관하는 곳.
 * - local(기본): 서버 폴더(file.upload-dir)에 저장하고 /uploads/** 로 제공한다. 개발·테스트용.
 * - supabase: Supabase Storage 공개 버킷에 저장한다. 재시작·재배포 때 파일이 사라지는 배포 환경(Render 무료)용.
 * 어느 쪽을 쓸지는 file.storage 설정(환경변수 FILE_STORAGE)으로 고른다.
 */
public interface ImageStore {

    /**
     * @param fileName    서버가 만든 파일 이름(UUID + 확장자). 사용자가 보낸 이름은 쓰지 않는다.
     * @param bytes       파일 내용(형식·용량 검사를 이미 통과한 것)
     * @param contentType image/jpeg, image/png, image/webp 중 하나
     * @return 화면에서 그대로 쓸 수 있는 사진 주소
     */
    String put(String fileName, byte[] bytes, String contentType) throws IOException;

    /** put이 돌려준 주소의 파일을 지운다. 실패해도 예외를 던지지 않는다(정리용). */
    void deleteQuietly(List<String> urls);
}
