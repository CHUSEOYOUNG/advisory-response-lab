package lab.upload.storage;

import java.io.IOException;
import java.nio.file.Path;

public interface FileStorage {

    /** 파일을 저장하고, 다운로드할 때 쓸 저장 이름을 돌려준다. */
    String store(String originalName, byte[] content) throws IOException;

    /** 저장 이름으로 실제 파일 경로를 찾는다. */
    Path load(String storedName) throws IOException;
}
