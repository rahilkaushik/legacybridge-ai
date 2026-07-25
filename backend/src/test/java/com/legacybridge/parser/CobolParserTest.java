package com.legacybridge.parser;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class CobolParserTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    public void testParseSampleCobol() throws Exception {
        String cobolSource =
                "000100 IDENTIFICATION DIVISION.\n" +
                "000200 PROGRAM-ID. TEST-PARSER.\n" +
                "000300 ENVIRONMENT DIVISION.\n" +
                "000400 INPUT-OUTPUT SECTION.\n" +
                "000500 FILE-CONTROL.\n" +
                "000600     SELECT CUST-FILE ASSIGN TO \"CUST.DAT\".\n" +
                "000700 DATA DIVISION.\n" +
                "000800 FILE SECTION.\n" +
                "000900 FD  CUST-FILE.\n" +
                "001000 01  CUST-REC.\n" +
                "001100     05  CUST-ID   PIC 9(5).\n" +
                "001200     05  CUST-NAME PIC X(30).\n" +
                "001300     05  CUST-BAL  PIC S9(7)V99.\n" +
                "001400 WORKING-STORAGE SECTION.\n" +
                "001500 77  WS-EOF        PIC X VALUE 'N'.\n" +
                "001600 PROCEDURE DIVISION.\n" +
                "001700 MAIN-PROCESS SECTION.\n" +
                "001800     OPEN INPUT CUST-FILE.\n" +
                "001900     PERFORM READ-RECORD.\n" +
                "002000     IF CUST-BAL > 1000.00\n" +
                "002100         PERFORM PROCESS-VIP-DISCOUNT\n" +
                "002200     ELSE\n" +
                "002300         PERFORM PROCESS-NORMAL\n" +
                "002400     END-IF.\n" +
                "002500     CALL \"ACCTS-API\" USING CUST-ID.\n" +
                "002600     CLOSE CUST-FILE.\n" +
                "002700     STOP RUN.";

        String json = CobolParser.parse(cobolSource);
        System.out.println("Parsed JSON Output:");
        System.out.println(json);

        assertNotNull(json);
        JsonNode root = objectMapper.readTree(json);

        // ── Assert divisions and sections ──────────────────────────────────
        // Expected order: IDENTIFICATION DIVISION, ENVIRONMENT DIVISION,
        // INPUT-OUTPUT SECTION, DATA DIVISION, FILE SECTION,
        // WORKING-STORAGE SECTION, PROCEDURE DIVISION, MAIN-PROCESS SECTION
        JsonNode divisions = root.path("divisionsAndSections");
        assertTrue(divisions.isArray());
        assertTrue(divisions.size() >= 4, "Should have at least 4 divisions/sections");

        // Find by name rather than fixed index so the test is robust to extra sections
        boolean hasIdentification = false;
        boolean hasEnvironment = false;
        boolean hasData = false;
        boolean hasProcedure = false;
        for (JsonNode d : divisions) {
            String name = d.path("name").asText();
            if (name.equals("IDENTIFICATION DIVISION")) hasIdentification = true;
            if (name.equals("ENVIRONMENT DIVISION"))   hasEnvironment  = true;
            if (name.equals("DATA DIVISION"))           hasData         = true;
            if (name.equals("PROCEDURE DIVISION"))     hasProcedure    = true;
        }
        assertTrue(hasIdentification, "Missing IDENTIFICATION DIVISION");
        assertTrue(hasEnvironment,    "Missing ENVIRONMENT DIVISION");
        assertTrue(hasData,           "Missing DATA DIVISION");
        assertTrue(hasProcedure,      "Missing PROCEDURE DIVISION");

        // ── Assert file selects ────────────────────────────────────────────
        JsonNode selects = root.path("fileSelects");
        assertTrue(selects.isArray());
        assertEquals(1, selects.size());
        assertEquals("CUST-FILE", selects.get(0).path("fileName").asText());
        assertEquals("CUST.DAT",  selects.get(0).path("assignTo").asText());

        // ── Assert variables ───────────────────────────────────────────────
        JsonNode variables = root.path("variables");
        assertTrue(variables.isArray());
        assertTrue(variables.size() >= 4, "Should have at least 4 variable entries");

        // Find variables by name
        JsonNode custRec  = findVarByName(variables, "CUST-REC");
        JsonNode custId   = findVarByName(variables, "CUST-ID");
        JsonNode custName = findVarByName(variables, "CUST-NAME");
        JsonNode custBal  = findVarByName(variables, "CUST-BAL");

        assertNotNull(custRec,  "CUST-REC not found");
        assertEquals(1, custRec.path("level").asInt());

        assertNotNull(custId,   "CUST-ID not found");
        assertEquals(5, custId.path("level").asInt());
        assertEquals("9(5)", custId.path("pic").asText());

        assertNotNull(custName, "CUST-NAME not found");
        assertEquals("X(30)", custName.path("pic").asText());

        assertNotNull(custBal,  "CUST-BAL not found");
        assertEquals("S9(7)V99", custBal.path("pic").asText());

        // ── Assert IF blocks ───────────────────────────────────────────────
        JsonNode ifs = root.path("ifBlocks");
        assertTrue(ifs.isArray());
        assertEquals(1, ifs.size(), "Should have exactly 1 IF block");
        assertEquals("CUST-BAL > 1000.00", ifs.get(0).path("condition").asText());
        String actionText = ifs.get(0).path("actionText").asText();
        assertTrue(actionText.contains("PROCESS-VIP-DISCOUNT"),
                "Action text should mention PROCESS-VIP-DISCOUNT, got: " + actionText);
        assertTrue(actionText.contains("PROCESS-NORMAL"),
                "Action text should mention PROCESS-NORMAL, got: " + actionText);

        // ── Assert calls and performs ──────────────────────────────────────
        JsonNode calls = root.path("callsAndPerforms");
        assertTrue(calls.isArray());
        assertTrue(calls.size() >= 2, "Should have at least 2 PERFORMs/CALLs");

        boolean hasPerformReadRecord = false;
        boolean hasCallAcctsApi      = false;
        for (JsonNode c : calls) {
            String type   = c.path("type").asText();
            String target = c.path("target").asText();
            if ("PERFORM".equals(type) && "READ-RECORD".equals(target)) hasPerformReadRecord = true;
            if ("CALL".equals(type)    && "ACCTS-API".equals(target))   hasCallAcctsApi      = true;
        }
        assertTrue(hasPerformReadRecord, "Should contain PERFORM READ-RECORD");
        assertTrue(hasCallAcctsApi,      "Should contain CALL ACCTS-API");

        System.out.println("✅ All assertions passed!");
    }

    private JsonNode findVarByName(JsonNode variables, String name) {
        for (JsonNode v : variables) {
            if (name.equalsIgnoreCase(v.path("name").asText())) {
                return v;
            }
        }
        return null;
    }
}
