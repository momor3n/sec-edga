package com.sec_edgar_monitor.pipeline;

import java.io.IOException;

@FunctionalInterface
public interface TextFetcher {
    String fetchText(String url) throws IOException, InterruptedException;
}
