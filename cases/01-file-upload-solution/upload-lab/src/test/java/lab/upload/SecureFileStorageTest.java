package lab.upload;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import lab.upload.storage.PathNotAllowedException;
import lab.upload.storage.RejectedFileException;
import lab.upload.storage.SecureFileStorage;
import lab.upload.storage.StorageProperties;

class SecureFileStorageTest {

    private static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A};

    @TempDir
    Path tmp;

    Path upload;
    Path webRoot;

    @BeforeEach
    void setUp() throws Exception {
        upload = Files.createDirectories(tmp.resolve("data/upload"));
        webRoot = Files.createDirectories(tmp.resolve("app/static"));
    }

    private StorageProperties props(List<String> allowedUpload, List<String> allowedDownload) {
        StorageProperties p = new StorageProperties();
        p.setUploadDir(upload.toString());
        p.setAllowedUploadDirs(allowedUpload);
        p.setAllowedDownloadDirs(allowedDownload);
        p.setWebRoot(webRoot.toString());
        return p;
    }

    private SecureFileStorage storage() throws Exception {
        return new SecureFileStorage(props(List.of(upload.toString()), List.of(upload.toString())));
    }

    // ---------- 설정 검증 (허용경로 필수) ----------

    @Test
    void 허용경로를_설정하지_않으면_기동하지_않는다() {
        assertThatThrownBy(() -> new SecureFileStorage(props(List.of(), List.of())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("필수");
    }

    @Test
    void 루트를_허용경로로_쓰면_기동하지_않는다() {
        assertThatThrownBy(() -> new SecureFileStorage(props(List.of("/"), List.of(upload.toString()))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("루트");
    }

    @Test
    void 웹_루트를_허용경로로_쓰면_기동하지_않는다() {
        assertThatThrownBy(() -> new SecureFileStorage(props(List.of(webRoot.toString()), List.of(upload.toString()))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("웹 루트");
    }

    @Test
    void 업로드_폴더가_웹_루트_안이면_기동하지_않는다() {
        Path inWebRoot = webRoot.resolve("upload");
        StorageProperties p = props(List.of(webRoot.getParent().toString()), List.of(upload.toString()));
        p.setUploadDir(inWebRoot.toString());
        p.setWebRoot(webRoot.toString());
        assertThatThrownBy(() -> new SecureFileStorage(p)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void 업로드_폴더가_허용경로_밖이면_기동하지_않는다() throws Exception {
        Path other = Files.createDirectories(tmp.resolve("other"));
        assertThatThrownBy(() -> new SecureFileStorage(props(List.of(other.toString()), List.of(upload.toString()))))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("허용경로 밖");
    }

    @Test
    void 심볼릭_링크로_지정한_허용경로는_실제_경로로_풀어서_비교한다() throws Exception {
        Path link = Files.createSymbolicLink(tmp.resolve("upload-link"), upload);
        SecureFileStorage s = new SecureFileStorage(props(List.of(link.toString()), List.of(link.toString())));
        String stored = s.store("a.png", PNG);
        assertThat(s.load(stored)).startsWith(upload.toRealPath());
    }

    // ---------- 업로드 ----------

    @Test
    void 저장_이름은_서버가_만든다() throws Exception {
        String stored = storage().store("내 사진.png", PNG);
        assertThat(stored).matches("[0-9a-f\\-]{36}\\.png");
        assertThat(upload.resolve(stored)).exists();
    }

    @Test
    void 확장자와_내용이_다르면_거부한다() {
        byte[] text = "not an image".getBytes(StandardCharsets.UTF_8);
        assertThatThrownBy(() -> storage().store("fake.png", text)).isInstanceOf(RejectedFileException.class);
    }

    @Test
    void 실행_가능한_확장자는_저장하지_않는다() throws Exception {
        SecureFileStorage s = storage();
        assertThatThrownBy(() -> s.store("shell.jsp", "test".getBytes(StandardCharsets.UTF_8)))
                .isInstanceOf(RejectedFileException.class);
        try (var files = Files.list(upload)) {
            assertThat(files).isEmpty();
        }
    }

    // ---------- 다운로드 ----------

    @Test
    void 상위_폴더로_나가는_이름은_거부한다() throws Exception {
        Files.writeString(tmp.resolve("data/secret.txt"), "outside");
        SecureFileStorage s = storage();
        assertThatThrownBy(() -> s.load("../secret.txt")).isInstanceOf(PathNotAllowedException.class);
        assertThatThrownBy(() -> s.load("..")).isInstanceOf(PathNotAllowedException.class);
        assertThatThrownBy(() -> s.load("/etc/passwd")).isInstanceOf(PathNotAllowedException.class);
    }

    @Test
    void 허용경로_밖을_가리키는_심볼릭_링크는_내려주지_않는다() throws Exception {
        Path secret = Files.writeString(tmp.resolve("secret.txt"), "outside");
        Files.createSymbolicLink(upload.resolve("innocent.txt"), secret);
        SecureFileStorage s = storage();
        assertThatThrownBy(() -> s.load("innocent.txt")).isInstanceOf(PathNotAllowedException.class);
    }

    @Test
    void 없는_파일은_404로_처리할_수_있게_구분한다() {
        assertThatThrownBy(() -> storage().load("nothing.png")).isInstanceOf(NoSuchFileException.class);
    }
}
