package com.sec_edgar_monitor.sec;

import java.io.IOException;

public class SecHttpException extends IOException {
    private final int statusCode;
    private final String reason;
    private final String errorBody;

    public SecHttpException(int statusCode, String reason, String errorBody, String url) {
        super("SEC HTTP error %d %s url=%s body=%s".formatted(statusCode, reason, url, errorBody));
        this.statusCode = statusCode;
        this.reason = reason;
        this.errorBody = errorBody;
    }

    public int statusCode() {
        return statusCode;
    }

    public String reason() {
        return reason;
    }

    public String errorBody() {
        return errorBody;
    }
}
