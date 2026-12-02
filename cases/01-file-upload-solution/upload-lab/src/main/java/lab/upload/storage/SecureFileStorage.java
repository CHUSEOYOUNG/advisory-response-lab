package lab.upload.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 조치 후 상태의 저장소.
 *
 * 1. 업·다운로드 허용경로가 설정돼 있지 않으면 기동하지 않는다.
 * 2. 허용경로는 심볼릭 링크를 풀어낸 실제 물리 경로로 비교한다.
 * 3. 드라이브 루트(/, C:\)나 웹 루트는 허용경로로 쓸 수 없다.
 * 4. 업로드 폴더는 웹 루트 밖에 있어야 한다. (올라간 파일이 URL로 실행되지 않게)
 * 5. 업로드 파일은 서버가 만든 이름(UUID)으로 저장한다.
 */
public class SecureFileStorage implements FileStorage {

    private final Path uploadDir;
    private final List<Path> allowedUploadDirs;
    private final List<Path> allowedDownloadDirs;

    public SecureFileStorage(StorageProperties props) throws IOException {
        Path webRoot = props.getWebRoot() == null ? null : realPathIfExists(props.getWebRoot());

        Files.createDirectories(Paths.get(props.getUploadDir()));
        this.uploadDir = Paths.get(props.getUploadDir()).toRealPath();

        this.allowedUploadDirs = resolveAllowed("업로드", props.getAllowedUploadDirs(), webRoot);
        this.allowedDownloadDirs = resolveAllowed("다운로드", props.getAllowedDownloadDirs(), webRoot);

        if (!isUnderAny(uploadDir, allowedUploadDirs)) {
            throw new IllegalStateException("업로드 폴더가 업로드 허용경로 밖에 있습니다: " + uploadDir);
        }
        if (webRoot != null && uploadDir.startsWith(webRoot)) {
            throw new IllegalStateException("업로드 폴더가 웹 루트 안에 있습니다: " + uploadDir);
        }
    }

    @Override
    public String store(String originalName, byte[] content) throws IOException {
        String ext = FileNameValidator.validate(originalName);
        MagicBytes.check(ext, content);

        String storedName = UUID.randomUUID() + "." + ext;
        Path target = uploadDir.resolve(storedName);
        if (!isUnderAny(target.getParent().toRealPath(), allowedUploadDirs)) {
            throw new PathNotAllowedException("업로드 허용경로 밖입니다.");
        }
        Files.write(target, content, StandardOpenOption.CREATE_NEW);
        return storedName;
    }

    @Override
    public Path load(String storedName) throws IOException {
        if (storedName == null || storedName.isBlank()
                || storedName.contains("/") || storedName.contains("\\") || storedName.contains("..")) {
            throw new PathNotAllowedException("허용하지 않는 파일 이름입니다.");
        }
        Path candidate = uploadDir.resolve(storedName).normalize();
        if (!Files.isRegularFile(candidate)) {
            throw new NoSuchFileException(storedName);
        }
        // 이름 검사를 통과해도 심볼릭 링크가 밖을 가리킬 수 있으므로 실제 경로로 한 번 더 확인
        Path real = candidate.toRealPath();
        if (!isUnderAny(real, allowedDownloadDirs)) {
            throw new PathNotAllowedException("다운로드 허용경로 밖의 파일입니다.");
        }
        return real;
    }

    private static List<Path> resolveAllowed(String kind, List<String> configured, Path webRoot) throws IOException {
        if (configured == null || configured.isEmpty()) {
            throw new IllegalStateException(kind + " 허용경로가 설정되지 않았습니다. (필수 설정)");
        }
        List<Path> result = new ArrayList<>();
        for (String dir : configured) {
            Path real = realPathIfExists(dir);
            if (real == null) {
                throw new IllegalStateException(kind + " 허용경로가 존재하지 않습니다: " + dir);
            }
            if (real.getParent() == null) {
                throw new IllegalStateException(kind + " 허용경로로 드라이브 루트를 쓸 수 없습니다: " + dir);
            }
            if (webRoot != null && (real.equals(webRoot) || real.startsWith(webRoot))) {
                throw new IllegalStateException(kind + " 허용경로로 웹 루트를 쓸 수 없습니다: " + dir);
            }
            result.add(real);
        }
        return List.copyOf(result);
    }

    private static Path realPathIfExists(String dir) throws IOException {
        Path path = Paths.get(dir);
        return Files.exists(path) ? path.toRealPath() : null;
    }

    private static boolean isUnderAny(Path path, List<Path> roots) {
        return roots.stream().anyMatch(path::startsWith);
    }
}
