package lab.upload.storage;

/** 허용경로 밖의 파일에 접근하려 할 때. HTTP 403으로 응답한다. */
public class PathNotAllowedException extends RuntimeException {

    public PathNotAllowedException(String message) {
        super(message);
    }
}
