package com.artech.portfolio.mf.service;

import java.util.Map;

public interface MfSummaryImportService {
    Map<String, Object> upload(Long clientId, String fileName, byte[] data, String password);
    java.util.List<com.artech.portfolio.mf.entity.MfImportBatch> list(Long clientId);
    Map<String, Object> report(Long batchId, Long clientId);
    void discard(Long batchId, Long clientId);
    Map<String, Object> accept(Long batchId, Long clientId, Map<Long, Map<String, String>> corrections);
}
