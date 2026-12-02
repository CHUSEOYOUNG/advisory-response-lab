package lab.upload.storage;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 조치 전 상태를 재현한 저장소. 비교용으로만 쓴다.
 *
 * - 사용자가 보낸 파일 이름을 그대로 저장 경로에 붙인다.
 * - 확장자를 검사하지 않는다.
 * - 다운로드할 때 경로가 업로드 폴더 밖으로 나가는지 확인하지 않는다.
 */
public class NaiveFileStorage implements FileStorage {

    private final Path uploadDir;

    public NaiveFileStorage(StorageProperties props) throws IOException {
        this.uploadDir = Paths.get(props.getUploadDir());
        Files.createDirectories(uploadDir);
    }

    @Override
    public String store(String originalName, byte[] content) throws IOException {
        Path target = uploadDir.resolve(originalName);
        Files.write(target, content);
        return originalName;
    }

    @Override
    public Path load(String storedName) {
        return uploadDir.resolve(storedName);
    }
}
