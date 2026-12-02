package lab.upload.web;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.util.Map;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import lab.upload.storage.FileStorage;
import lab.upload.storage.PathNotAllowedException;
import lab.upload.storage.RejectedFileException;

/**
 * 업로드: POST /files (multipart, 필드명 file)
 * 다운로드: GET /files?name={저장 이름}
 */
@RestController
public class FileController {

    private final FileStorage storage;

    public FileController(FileStorage storage) {
        this.storage = storage;
    }

    @PostMapping("/files")
    public Map<String, String> upload(@RequestParam("file") MultipartFile file) throws IOException {
        String storedName = storage.store(file.getOriginalFilename(), file.getBytes());
        return Map.of("storedName", storedName);
    }

    @GetMapping("/files")
    public ResponseEntity<Resource> download(@RequestParam("name") String name) throws IOException {
        Path path = storage.load(name);
        if (!Files.isRegularFile(path)) {
            throw new NoSuchFileException(name);
        }
        // 브라우저가 화면에 띄우지 않고 내려받도록 고정한다.
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_OCTET_STREAM)
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(path.getFileName().toString()).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .body(new FileSystemResource(path));
    }

    @ExceptionHandler(RejectedFileException.class)
    public ResponseEntity<Map<String, String>> rejected(RejectedFileException e) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(PathNotAllowedException.class)
    public ResponseEntity<Map<String, String>> notAllowed(PathNotAllowedException e) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", e.getMessage()));
    }

    @ExceptionHandler(NoSuchFileException.class)
    public ResponseEntity<Map<String, String>> notFound(NoSuchFileException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", "파일이 없습니다."));
    }
}
