package lab.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import lab.upload.storage.FileNameValidator;
import lab.upload.storage.RejectedFileException;

class FileNameValidatorTest {

    @ParameterizedTest(name = "허용: {0}")
    @ValueSource(strings = {"report.pdf", "사진.PNG", "data.xlsx", "회의록.hwp", "notes.v2.txt"})
    void 업무_파일은_통과한다(String name) {
        assertThat(FileNameValidator.validate(name)).isNotBlank();
    }

    @ParameterizedTest(name = "거부: {0}")
    @ValueSource(strings = {
            "shell.jsp",          // 서버 스크립트
            "shell.JSP",          // 대소문자 우회
            "shell.jspx",
            "a.jsp.png",          // 이중 확장자 (앞쪽)
            "a.png.jsp",          // 이중 확장자 (뒤쪽)
            "a.jsp.",             // Windows 끝 점 제거 우회
            "a.jsp ",             // Windows 끝 공백 제거 우회
            "a.asp;.jpg",         // IIS 세미콜론 우회
            "a.jsp::$DATA",       // Windows 대체 데이터 스트림
            "setup.exe", "run.bat", "run.sh", "run.ps1", "install.msi", "macro.vbs",  // 권고에 나온 확장자
            "page.html", "image.svg",  // 브라우저에서 스크립트 실행 가능
            "noext",              // 확장자 없음
            "archive.7z"          // 허용 목록에 없음
    })
    void 실행_가능하거나_허용되지_않은_이름은_거부한다(String name) {
        assertThatThrownBy(() -> FileNameValidator.validate(name)).isInstanceOf(RejectedFileException.class);
    }

    @ParameterizedTest(name = "경로 포함 거부: {0}")
    @ValueSource(strings = {"../a.png", "dir/a.png", "..\\a.png", "C:\\temp\\a.png"})
    void 경로가_들어간_이름은_거부한다(String name) {
        assertThatThrownBy(() -> FileNameValidator.validate(name)).isInstanceOf(RejectedFileException.class);
    }

    @org.junit.jupiter.api.Test
    void 널_바이트로_이름을_자르는_시도는_거부한다() {
        assertThatThrownBy(() -> FileNameValidator.validate("a.jsp\u0000.png"))
                .isInstanceOf(RejectedFileException.class);
    }
}
