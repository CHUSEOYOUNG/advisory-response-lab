package lab.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 같은 요청을 조치 전(naive)과 조치 후(secure)에 보내 결과를 비교한다.
 * 업로드 내용은 무해한 텍스트이고, 확인하는 것은 "서버가 이름·경로를 검증하는가"뿐이다.
 */
class BeforeAfterTest {

    static Path newWorkspace(String prefix) {
        try {
            Path root = Files.createTempDirectory(prefix);
            Files.createDirectories(root.resolve("upload"));
            Files.createDirectories(root.resolve("static"));
            Files.writeString(root.resolve("secret.txt"), "outside-of-upload-dir");
            return root;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    static void register(DynamicPropertyRegistry r, Path root, String mode) {
        r.add("lab.storage.mode", () -> mode);
        r.add("lab.storage.upload-dir", () -> root.resolve("upload").toString());
        r.add("lab.storage.allowed-upload-dirs[0]", () -> root.resolve("upload").toString());
        r.add("lab.storage.allowed-download-dirs[0]", () -> root.resolve("upload").toString());
        r.add("lab.storage.web-root", () -> root.resolve("static").toString());
    }

    static MockMultipartFile file(String name) {
        return new MockMultipartFile("file", name, "application/octet-stream",
                "test".getBytes(StandardCharsets.UTF_8));
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    class 조치_전 {

        static final Path ROOT = newWorkspace("naive");

        @DynamicPropertySource
        static void props(DynamicPropertyRegistry r) {
            register(r, ROOT, "naive");
        }

        @Autowired
        MockMvc mvc;

        @Test
        void jsp_파일이_원래_이름_그대로_저장된다() throws Exception {
            mvc.perform(multipart("/files").file(file("shell.jsp")))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.storedName").value("shell.jsp"));
            assertThat(ROOT.resolve("upload/shell.jsp")).exists();
        }

        @Test
        void 파일_이름의_경로를_따라_업로드_폴더_밖에_저장된다() throws Exception {
            mvc.perform(multipart("/files").file(file("../escaped.txt"))).andExpect(status().isOk());
            assertThat(ROOT.resolve("escaped.txt")).exists();
        }

        @Test
        void 업로드_폴더_밖의_파일을_내려준다() throws Exception {
            mvc.perform(get("/files").param("name", "../secret.txt"))
                    .andExpect(status().isOk())
                    .andExpect(content().string("outside-of-upload-dir"));
        }
    }

    @Nested
    @SpringBootTest
    @AutoConfigureMockMvc
    class 조치_후 {

        static final Path ROOT = newWorkspace("secure");

        @DynamicPropertySource
        static void props(DynamicPropertyRegistry r) {
            register(r, ROOT, "secure");
        }

        @Autowired
        MockMvc mvc;

        @Test
        void jsp_파일은_400으로_거부된다() throws Exception {
            mvc.perform(multipart("/files").file(file("shell.jsp"))).andExpect(status().isBadRequest());
            assertThat(ROOT.resolve("upload/shell.jsp")).doesNotExist();
        }

        @Test
        void 경로가_들어간_파일_이름은_400으로_거부된다() throws Exception {
            mvc.perform(multipart("/files").file(file("../escaped.txt"))).andExpect(status().isBadRequest());
            assertThat(ROOT.resolve("escaped.txt")).doesNotExist();
        }

        @Test
        void 업로드_폴더_밖의_파일은_403으로_막힌다() throws Exception {
            mvc.perform(get("/files").param("name", "../secret.txt")).andExpect(status().isForbidden());
        }

        @Test
        void 정상_파일은_서버가_만든_이름으로_저장되고_내려받을_수_있다() throws Exception {
            String body = mvc.perform(multipart("/files").file(file("회의록.txt")))
                    .andExpect(status().isOk())
                    .andReturn().getResponse().getContentAsString();
            String stored = body.replaceAll(".*\"storedName\":\"([^\"]+)\".*", "$1");
            assertThat(stored).endsWith(".txt").doesNotContain("회의록");

            mvc.perform(get("/files").param("name", stored))
                    .andExpect(status().isOk())
                    .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.startsWith("attachment")))
                    .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                    .andExpect(content().string("test"));
        }
    }
}
