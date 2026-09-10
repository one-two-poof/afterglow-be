package com.afterglow.service;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.PushbackInputStream;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/**
 * CSV import 서비스들이 공유하는 자잘한 헬퍼. 이 프로젝트로 들어오는 CSV(엑셀/DB 툴 내보내기)는
 * 전부 UTF-8 BOM(EF BB BF)이 붙어있는데, 그냥 InputStreamReader로 읽으면 BOM이 첫 헤더 컬럼명
 * 앞에 섞여 들어가(예: "id" → "﻿id") 그 컬럼을 이름으로 조회하면 못 찾는다. 흔히 첫 컬럼은
 * 안 쓰는 값(id 등)이라 안 걸리다가, cultural_space_details.csv처럼 첫 컬럼이 실제로 쓰는
 * place_id일 때 바로 터진다.
 */
final class CsvImportSupport {

    private CsvImportSupport() {
    }

    static Reader bomAwareUtf8Reader(InputStream in) throws IOException {
        PushbackInputStream pushback = new PushbackInputStream(in, 3);
        byte[] head = new byte[3];
        int read = pushback.read(head, 0, 3);
        boolean isBom = read == 3
                && (head[0] & 0xFF) == 0xEF
                && (head[1] & 0xFF) == 0xBB
                && (head[2] & 0xFF) == 0xBF;
        if (!isBom && read > 0) {
            pushback.unread(head, 0, read);
        }
        return new InputStreamReader(pushback, StandardCharsets.UTF_8);
    }
}
