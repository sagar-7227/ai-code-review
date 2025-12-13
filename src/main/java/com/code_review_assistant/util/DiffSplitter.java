package com.code_review_assistant.util;

import java.util.ArrayList;
import java.util.List;

public class DiffSplitter {

    public static class FileDiff {
        private final String filePath;
        private final String diffContent;

        public FileDiff(String filePath, String diffContent) {
            this.filePath = filePath;
            this.diffContent = diffContent;
        }

        public String getFilePath() {
            return filePath;
        }

        public String getDiffContent() {
            return diffContent;
        }
    }

    public static List<FileDiff> splitIntoFiles(String fullDiff) {
        List<FileDiff> result = new ArrayList<>();

        if (fullDiff == null || fullDiff.isEmpty()) {
            return result;
        }

        String[] lines = fullDiff.split("\n");

        String currentFile = null;
        StringBuilder currentChunk = new StringBuilder();

        for (String line : lines) {

            if (line.startsWith("diff --git")) {

                if (currentFile != null) {
                    result.add(new FileDiff(currentFile, currentChunk.toString()));
                }

                currentChunk = new StringBuilder();
                currentChunk.append(line).append("\n");

                // Extract file name from "a/xxx b/xxx"
                String[] parts = line.split(" ");
                if (parts.length >= 4) {
                    String path = parts[2].replace("a/", "");
                    currentFile = path;
                }

            } else {
                currentChunk.append(line).append("\n");
            }
        }

        if (currentFile != null) {
            result.add(new FileDiff(currentFile, currentChunk.toString()));
        }

        return result;
    }
}