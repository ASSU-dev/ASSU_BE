package com.assu.server.infra.s3;

import com.assu.server.global.util.TransactionCallbacks;
import java.util.Collection;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class S3FileCleaner {

    private final AmazonS3Manager amazonS3Manager;
    private final ImageCdnManager imageCdnManager;

    // 롤백되면 DB에는 남는데 파일만 사라지므로 커밋 후에 지운다
    public void deleteAfterCommit(Collection<String> keys) {
        List<String> targets =
                keys.stream().filter(key -> key != null && !key.isBlank()).toList();
        if (targets.isEmpty()) {
            return;
        }
        TransactionCallbacks.runAfterCommit(() -> targets.forEach(this::deleteQuietly));
    }

    private void deleteQuietly(String key) {
        try {
            amazonS3Manager.deleteFile(key);
            imageCdnManager.invalidate(key);
        } catch (RuntimeException e) {
            log.warn("커밋 후 S3 파일 삭제 실패: key={}", key, e);
        }
    }
}
