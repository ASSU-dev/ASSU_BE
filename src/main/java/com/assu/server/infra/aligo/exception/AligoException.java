package com.assu.server.infra.aligo.exception;

import com.assu.server.global.apiPayload.code.BaseErrorCode;
import com.assu.server.global.exception.GeneralException;

public class AligoException extends GeneralException {

    public AligoException(BaseErrorCode errorCode) {
        super(errorCode);
    }

    public AligoException(BaseErrorCode errorCode, String message) {
        super(errorCode, message);
    }

    public AligoException(BaseErrorCode errorCode, String message, Throwable cause) {
        super(errorCode, message, cause);
    }
}
