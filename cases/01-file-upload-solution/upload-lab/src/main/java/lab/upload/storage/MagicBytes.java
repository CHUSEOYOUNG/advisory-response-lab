package lab.upload.storage;

import java.util.Map;

/**
 * 확장자와 실제 내용이 맞는지 파일 앞부분(시그니처)으로 확인한다.
 * 이름만 shell.png 로 바꾼 텍스트 파일을 거르기 위한 것이다.
 *
 * txt 처럼 시그니처가 없는 형식은 검사하지 않는다. 이 검사는 보조 수단이고,
 * 실행을 막는 핵심은 "웹 루트 밖에 저장"과 "실행 확장자 거부"다.
 */
public final class MagicBytes {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G'};
    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF};
    private static final byte[] GIF = {'G', 'I', 'F', '8'};
    private static final byte[] PDF = {'%', 'P', 'D', 'F'};
    /** docx, xlsx, pptx, hwpx 는 zip 형식 */
    private static final byte[] ZIP = {'P', 'K', 0x03, 0x04};
    /** hwp, doc, xls, ppt 는 OLE 복합 문서 형식 */
    private static final byte[] OLE = {(byte) 0xD0, (byte) 0xCF, 0x11, (byte) 0xE0};

    private static final Map<String, byte[]> SIGNATURES = Map.ofEntries(
            Map.entry("png", PNG),
            Map.entry("jpg", JPG),
            Map.entry("jpeg", JPG),
            Map.entry("gif", GIF),
            Map.entry("pdf", PDF),
            Map.entry("docx", ZIP),
            Map.entry("xlsx", ZIP),
            Map.entry("pptx", ZIP),
            Map.entry("hwpx", ZIP),
            Map.entry("hwp", OLE),
            Map.entry("doc", OLE),
            Map.entry("xls", OLE),
            Map.entry("ppt", OLE));

    private MagicBytes() {
    }

    public static void check(String ext, byte[] content) {
        byte[] expected = SIGNATURES.get(ext);
        if (expected == null) {
            return;
        }
        if (content.length < expected.length) {
            throw new RejectedFileException("파일 내용이 확장자(" + ext + ")와 맞지 않습니다.");
        }
        for (int i = 0; i < expected.length; i++) {
            if (content[i] != expected[i]) {
                throw new RejectedFileException("파일 내용이 확장자(" + ext + ")와 맞지 않습니다.");
            }
        }
    }
}
