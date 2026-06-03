package com.sec_edgar_monitor.pipeline;

@FunctionalInterface
public interface ArchiveUrlBuilder {
    String archiveUrl(String path);
}
