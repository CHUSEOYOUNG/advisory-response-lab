package lab.upload.storage;

import java.util.ArrayList;
import java.util.List;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 업로드 저장소 설정.
 *
 * mode=naive  : 조치 전 상태 (검증 없음)
 * mode=secure : 조치 후 상태 (확장자 허용 목록 + 업·다운로드 허용경로)
 */
@ConfigurationProperties(prefix = "lab.storage")
public class StorageProperties {

    public enum Mode { NAIVE, SECURE }

    private Mode mode = Mode.SECURE;

    /** 업로드 파일이 실제로 저장되는 폴더 */
    private String uploadDir = "./data/upload";

    /** 업로드 허용경로. 이 폴더(하위 포함) 밖으로는 저장하지 않는다. */
    private List<String> allowedUploadDirs = new ArrayList<>();

    /** 다운로드 허용경로. 이 폴더(하위 포함) 밖의 파일은 내려주지 않는다. */
    private List<String> allowedDownloadDirs = new ArrayList<>();

    /** 웹 루트. 업로드 폴더가 이 안에 있으면 기동을 막는다. */
    private String webRoot;

    public Mode getMode() { return mode; }
    public void setMode(Mode mode) { this.mode = mode; }

    public String getUploadDir() { return uploadDir; }
    public void setUploadDir(String uploadDir) { this.uploadDir = uploadDir; }

    public List<String> getAllowedUploadDirs() { return allowedUploadDirs; }
    public void setAllowedUploadDirs(List<String> allowedUploadDirs) { this.allowedUploadDirs = allowedUploadDirs; }

    public List<String> getAllowedDownloadDirs() { return allowedDownloadDirs; }
    public void setAllowedDownloadDirs(List<String> allowedDownloadDirs) { this.allowedDownloadDirs = allowedDownloadDirs; }

    public String getWebRoot() { return webRoot; }
    public void setWebRoot(String webRoot) { this.webRoot = webRoot; }
}
