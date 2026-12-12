package com.assu.server.domain.partnership.service;

import java.util.List;

public interface PaperStudentDataPort {

    void deleteSavedPapers(List<Long> paperIds);

    List<Long> findPaperIdsWithUsage(List<Long> paperIds);
}
