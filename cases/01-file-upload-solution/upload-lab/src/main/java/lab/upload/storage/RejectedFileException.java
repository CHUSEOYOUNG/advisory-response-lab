package lab.upload.storage;

/** 업로드를 거부할 때 (확장자, 파일 이름, 내용 불일치). HTTP 400으로 응답한다. */
public class RejectedFileException extends RuntimeException {

    public RejectedFileException(String message) {
        super(message);
    }
}
