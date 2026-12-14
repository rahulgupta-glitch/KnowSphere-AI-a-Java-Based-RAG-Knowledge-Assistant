package com.knowsphere.ingestion;

import java.nio.file.Path;

public interface DocumentParser {
    DocType supports();

    ParsedDocument parse(Path file);
}
