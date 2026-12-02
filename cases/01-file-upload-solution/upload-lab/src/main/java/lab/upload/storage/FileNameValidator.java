package lab.upload.storage;

import java.util.Locale;
import java.util.Set;

/**
 * 업로드 파일 이름 검증.
 *
 * 차단 목록만 쓰면 새 확장자가 나올 때마다 빠진다. 그래서 마지막 확장자는 허용 목록으로 검사하고,
 * 이름 중간에 실행 가능한 확장자가 끼어 있는 경우(a.jsp.png)는 차단 목록으로 한 번 더 막는다.
 */
public final class FileNameValidator {

    /** 업무상 받는 파일만 허용 */
    static final Set<String> ALLOWED = Set.of(
            "pdf", "png", "jpg", "jpeg", "gif",
            "hwp", "hwpx", "doc", "docx", "xls", "xlsx", "ppt", "pptx", "txt");

    /** 서버나 브라우저에서 실행될 수 있는 확장자. 이름 어디에 있어도 거부한다. */
    static final Set<String> EXECUTABLE = Set.of(
            // 서버 측 스크립트
            "jsp", "jspx", "jspf", "jsw", "jsv", "php", "php3", "php4", "php5", "phtml", "pht",
            "asp", "aspx", "asa", "cer", "cgi", "pl", "py",
            // 실행 파일·스크립트 (권고에서 예로 든 확장자 포함)
            "exe", "bat", "cmd", "com", "sh", "ps1", "msi", "vbs", "jar", "war", "class",
            // 브라우저에서 스크립트가 실행될 수 있는 형식
            "html", "htm", "xhtml", "svg", "js");

    private FileNameValidator() {
    }

    /**
     * 파일 이름을 검사하고, 통과하면 소문자 확장자를 돌려준다.
     *
     * @throws RejectedFileException 허용하지 않는 이름
     */
    public static String validate(String originalName) {
        if (originalName == null || originalName.isBlank()) {
            throw new RejectedFileException("파일 이름이 없습니다.");
        }
        for (char c : originalName.toCharArray()) {
            if (Character.isISOControl(c)) {
                // 널 바이트(a.jsp\0.png)처럼 중간에서 이름을 자르는 문자
                throw new RejectedFileException("파일 이름에 제어 문자가 있습니다.");
            }
        }
        if (originalName.contains("/") || originalName.contains("\\")) {
            // 경로를 떼어 내고 받아 주지 않고 아예 거부한다. 경로를 보낸 요청 자체가 비정상이다.
            throw new RejectedFileException("파일 이름에 경로가 들어 있습니다.");
        }
        if (originalName.contains(";") || originalName.contains(":")) {
            // a.asp;.jpg (IIS), a.jsp::$DATA (Windows 대체 데이터 스트림)
            throw new RejectedFileException("파일 이름에 허용하지 않는 문자가 있습니다.");
        }
        if (originalName.endsWith(".") || originalName.endsWith(" ")) {
            // Windows는 끝의 점·공백을 지워서 a.jsp. 가 a.jsp 로 저장된다.
            throw new RejectedFileException("파일 이름이 점이나 공백으로 끝납니다.");
        }

        String lower = originalName.toLowerCase(Locale.ROOT);
        String[] parts = lower.split("\\.");
        if (parts.length < 2) {
            throw new RejectedFileException("확장자가 없습니다.");
        }
        for (int i = 1; i < parts.length; i++) {
            if (EXECUTABLE.contains(parts[i].trim())) {
                throw new RejectedFileException("실행 가능한 확장자가 포함되어 있습니다: " + parts[i]);
            }
        }
        String ext = parts[parts.length - 1];
        if (!ALLOWED.contains(ext)) {
            throw new RejectedFileException("허용하지 않는 확장자입니다: " + ext);
        }
        return ext;
    }
}
