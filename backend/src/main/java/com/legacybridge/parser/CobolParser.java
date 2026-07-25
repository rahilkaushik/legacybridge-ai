package com.legacybridge.parser;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.Data;
import java.io.BufferedReader;
import java.io.StringReader;
import java.util.*;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public class CobolParser {

    private static final ObjectMapper objectMapper = new ObjectMapper();

    @Data
    public static class DivisionInfo {
        private String name;
        private String type; // DIVISION or SECTION
    }

    @Data
    public static class VariableInfo {
        private int level;
        private String name;
        private String pic;
    }

    @Data
    public static class SelectInfo {
        private String fileName;
        private String assignTo;
    }

    @Data
    public static class IfBlockInfo {
        private String condition;
        private String actionText;
    }

    @Data
    public static class CallInfo {
        private String type; // PERFORM or CALL
        private String target;
        private String rawText;
    }

    @Data
    public static class ParsedStructure {
        private List<DivisionInfo> divisionsAndSections = new ArrayList<>();
        private List<VariableInfo> variables = new ArrayList<>();
        private List<SelectInfo> fileSelects = new ArrayList<>();
        private List<IfBlockInfo> ifBlocks = new ArrayList<>();
        private List<CallInfo> callsAndPerforms = new ArrayList<>();
    }

    public static String parse(String cobolSource) throws Exception {
        ParsedStructure struct = new ParsedStructure();
        List<String> cleanedLines = cleanCobolSource(cobolSource);
        
        // Patterns
        Pattern divisionPattern = Pattern.compile("^\\s*(IDENTIFICATION|ENVIRONMENT|DATA|PROCEDURE)\\s+DIVISION\\b", Pattern.CASE_INSENSITIVE);
        Pattern sectionPattern = Pattern.compile("^\\s*([A-Za-z0-9-]+)\\s+SECTION\\b", Pattern.CASE_INSENSITIVE);
        Pattern selectPattern = Pattern.compile("SELECT\\s+([A-Za-z0-9-]+)\\s+ASSIGN\\s+TO\\s+[\"']?([A-Za-z0-9-.]+)[\"']?", Pattern.CASE_INSENSITIVE);
        // Level number 01-49, 77, 88
        Pattern varPattern = Pattern.compile("^\\s*(0[1-9]|[1-4][0-9]|77|88)\\s+([A-Za-z0-9-]+)(?:\\s+PIC(?:TURE)?\\s+([A-Za-z0-9()]+))?", Pattern.CASE_INSENSITIVE);

        StringBuilder procedureCode = new StringBuilder();
        boolean inProcedureDivision = false;

        for (String line : cleanedLines) {
            String trimmed = line.trim();
            if (trimmed.isEmpty()) {
                continue;
            }

            // Check Division
            Matcher divMatcher = divisionPattern.matcher(trimmed);
            if (divMatcher.find()) {
                DivisionInfo div = new DivisionInfo();
                div.setName(divMatcher.group(1).toUpperCase() + " DIVISION");
                div.setType("DIVISION");
                struct.divisionsAndSections.add(div);
                if ("PROCEDURE".equalsIgnoreCase(divMatcher.group(1))) {
                    inProcedureDivision = true;
                } else {
                    inProcedureDivision = false;
                }
                continue;
            }

            // Check Section
            Matcher sectMatcher = sectionPattern.matcher(trimmed);
            if (sectMatcher.find()) {
                DivisionInfo sect = new DivisionInfo();
                sect.setName(sectMatcher.group(1).toUpperCase() + " SECTION");
                sect.setType("SECTION");
                struct.divisionsAndSections.add(sect);
                if (inProcedureDivision) {
                    procedureCode.append(line).append("\n");
                }
                continue;
            }

            // If in procedure division, accumulate for nested IF and perform scanning
            if (inProcedureDivision) {
                procedureCode.append(line).append("\n");
            } else {
                // Parse SELECT declarations (typically in Environment Division)
                Matcher selectMatcher = selectPattern.matcher(trimmed);
                if (selectMatcher.find()) {
                    SelectInfo sel = new SelectInfo();
                    sel.setFileName(selectMatcher.group(1).toUpperCase());
                    sel.setAssignTo(selectMatcher.group(2));
                    struct.fileSelects.add(sel);
                }

                // Parse Variable Declarations (typically in Data Division)
                Matcher varMatcher = varPattern.matcher(trimmed);
                if (varMatcher.find()) {
                    VariableInfo var = new VariableInfo();
                    var.setLevel(Integer.parseInt(varMatcher.group(1)));
                    var.setName(varMatcher.group(2).toUpperCase());
                    var.setPic(varMatcher.group(3) != null ? varMatcher.group(3).toUpperCase() : null);
                    struct.variables.add(var);
                }
            }
        }

        // Parse Procedure Division Code (IF blocks, PERFORMs, CALLs)
        parseProcedureDivision(procedureCode.toString(), struct);

        return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(struct);
    }

    private static List<String> cleanCobolSource(String cobolSource) throws Exception {
        List<String> cleaned = new ArrayList<>();
        BufferedReader reader = new BufferedReader(new StringReader(cobolSource));
        String line;
        while ((line = reader.readLine()) != null) {
            // Strip sequence numbers (columns 1-6)
            String content = line;
            if (content.length() > 6) {
                // Column 7 (index 6) is the indicator column
                char indicator = content.charAt(6);
                if (indicator == '*' || indicator == '/') {
                    // Skip comment lines
                    continue;
                }
                content = content.substring(7);
            } else {
                content = "";
            }
            
            // Remove inline comments starting with double hyphen or similar, if any.
            // standard COBOL doesn't have inline comments, but some dialects use *>
            int inlineCommentIndex = content.indexOf("*>");
            if (inlineCommentIndex != -1) {
                content = content.substring(0, inlineCommentIndex);
            }
            
            // Strip columns after 72 if traditional format, but let's assume free format or trim the line.
            // Traditional COBOL restricts text to column 72.
            if (content.length() > 65) {
                content = content.substring(0, 65);
            }

            cleaned.add(content);
        }
        return cleaned;
    }

    private static void parseProcedureDivision(String procCode, ParsedStructure struct) {
        // Tokenize the procedure division
        // We will split on whitespace but keep periods as separate tokens if they end a sentence.
        List<String> tokens = tokenize(procCode);
        
        // Structure to track active IF blocks
        // Stack holds active IfBlockInfo builders
        Stack<IfBlockBuilder> ifStack = new Stack<>();
        
        for (int i = 0; i < tokens.size(); i++) {
            String token = tokens.get(i);
            String upperToken = token.toUpperCase();
            
            // Handle PERFORM / CALL statements
            if ("PERFORM".equals(upperToken)) {
                // Format: PERFORM target [UNTIL/TIMES...] or PERFORM UNTIL ...
                if (i + 1 < tokens.size()) {
                    String next = tokens.get(i + 1);
                    if (!"UNTIL".equalsIgnoreCase(next) && !"VARYING".equalsIgnoreCase(next)) {
                        CallInfo call = new CallInfo();
                        call.setType("PERFORM");
                        call.setTarget(next.toUpperCase().replace(".", ""));
                        
                        // Capture raw text up to end of statement
                        StringBuilder raw = new StringBuilder("PERFORM " + next);
                        int offset = 2;
                        while (i + offset < tokens.size()) {
                            String lookahead = tokens.get(i + offset);
                            if (isStatementTerminator(lookahead) || isVerb(lookahead)) {
                                break;
                            }
                            raw.append(" ").append(lookahead);
                            offset++;
                        }
                        call.setRawText(raw.toString());
                        struct.callsAndPerforms.add(call);
                    }
                }
            } else if ("CALL".equals(upperToken)) {
                // Format: CALL "program" [USING ...]
                if (i + 1 < tokens.size()) {
                    String next = tokens.get(i + 1);
                    CallInfo call = new CallInfo();
                    call.setType("CALL");
                    call.setTarget(next.replace("\"", "").replace("'", "").replace(".", "").toUpperCase());
                    
                    StringBuilder raw = new StringBuilder("CALL " + next);
                    int offset = 2;
                    while (i + offset < tokens.size()) {
                        String lookahead = tokens.get(i + offset);
                        if (isStatementTerminator(lookahead) || isVerb(lookahead)) {
                            break;
                        }
                        raw.append(" ").append(lookahead);
                        offset++;
                    }
                    call.setRawText(raw.toString());
                    struct.callsAndPerforms.add(call);
                }
            }
            
            // Handle IF / END-IF scope
            if ("IF".equals(upperToken)) {
                IfBlockBuilder builder = new IfBlockBuilder();
                builder.setStartIndex(i);
                ifStack.push(builder);
            } else if ("END-IF".equals(upperToken) || "END-IF.".equals(upperToken)) {
                if (!ifStack.isEmpty()) {
                    IfBlockBuilder builder = ifStack.pop();
                    builder.setEndIndex(i);
                    struct.ifBlocks.add(builder.build(tokens));
                }
            } else if (token.endsWith(".") && !isNumeric(token)) {
                // A period terminates all current IF statements in COBOL!
                while (!ifStack.isEmpty()) {
                    IfBlockBuilder builder = ifStack.pop();
                    builder.setEndIndex(i);
                    struct.ifBlocks.add(builder.build(tokens));
                }
            }
        }
        
        // Clean up any unclosed IFs at end of file
        while (!ifStack.isEmpty()) {
            IfBlockBuilder builder = ifStack.pop();
            builder.setEndIndex(tokens.size() - 1);
            struct.ifBlocks.add(builder.build(tokens));
        }
    }

    private static List<String> tokenize(String code) {
        List<String> tokens = new ArrayList<>();
        // Split by spaces but also separate periods if they are sentence terminators.
        // A period is a sentence terminator if it is preceded by a word and followed by space or end of string.
        String[] words = code.split("\\s+");
        for (String w : words) {
            if (w.isEmpty()) continue;
            if (w.endsWith(".") && w.length() > 1 && !isNumeric(w)) {
                tokens.add(w.substring(0, w.length() - 1));
                tokens.add(".");
            } else {
                tokens.add(w);
            }
        }
        return tokens;
    }

    private static boolean isStatementTerminator(String token) {
        return ".".equals(token) || "END-IF".equalsIgnoreCase(token) || "END-PERFORM".equalsIgnoreCase(token);
    }

    private static boolean isVerb(String token) {
        String upper = token.toUpperCase();
        return "MOVE".equals(upper) || "ADD".equals(upper) || "SUBTRACT".equals(upper) || 
               "MULTIPLY".equals(upper) || "DIVIDE".equals(upper) || "PERFORM".equals(upper) || 
               "CALL".equals(upper) || "IF".equals(upper) || "SET".equals(upper) || 
               "OPEN".equals(upper) || "CLOSE".equals(upper) || "READ".equals(upper) || 
               "WRITE".equals(upper) || "DISPLAY".equals(upper) || "STOP".equals(upper) ||
               "GO".equals(upper) || "EVALUATE".equals(upper);
    }

    private static boolean isNumeric(String str) {
        return str.matches("-?\\d+(\\.\\d+)?");
    }

    private static class IfBlockBuilder {
        private int startIndex;
        private int endIndex;

        public void setStartIndex(int idx) { this.startIndex = idx; }
        public void setEndIndex(int idx) { this.endIndex = idx; }

        public IfBlockInfo build(List<String> tokens) {
            IfBlockInfo info = new IfBlockInfo();
            
            // Condition starts after 'IF' and ends before the first executable statement verb.
            // Let's scan from startIndex + 1 until we find a verb or period or end of block.
            int condEnd = startIndex + 1;
            while (condEnd < endIndex) {
                String t = tokens.get(condEnd);
                if (isVerb(t) || ".".equals(t) || "ELSE".equalsIgnoreCase(t)) {
                    break;
                }
                condEnd++;
            }
            
            StringBuilder cond = new StringBuilder();
            for (int i = startIndex + 1; i < condEnd; i++) {
                cond.append(tokens.get(i)).append(" ");
            }
            info.setCondition(cond.toString().trim());
            
            StringBuilder action = new StringBuilder();
            for (int i = condEnd; i <= endIndex; i++) {
                String t = tokens.get(i);
                if ("END-IF".equalsIgnoreCase(t) || ".".equals(t)) {
                    continue;
                }
                action.append(t).append(" ");
            }
            info.setActionText(action.toString().trim());
            
            return info;
        }
    }
}
