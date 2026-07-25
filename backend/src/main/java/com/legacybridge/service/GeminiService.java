package com.legacybridge.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
public class GeminiService {

    private static final String BUSINESS_RULE_EXTRACTION_PROMPT = """
You are extracting business rules from COBOL source code for review by
business analysts who cannot read COBOL. Accuracy and completeness matter
more than a clean-looking output. A missing or wrong rule in a
banking/insurance system can cause real financial harm.

COBOL SOURCE:
{cobol_source}

PARSED STRUCTURE (from structural parser, for reference — verify against
the raw source above, do not trust this JSON alone):
{parsed_structure_json}

STEP 1 — INVENTORY EVERY CONDITIONAL AND COMPUTE CONSTRUCT
List every EVALUATE, IF/ELSE chain (all branches incl. default), PERFORM
UNTIL, COMPUTE/ADD/SUBTRACT/MULTIPLY/DIVIDE, file status check, READ
INVALID KEY / AT END branch, and 88-level condition-name, in source order,
with paragraph name and line range. For any PERFORM target named inside a
branch, also walk into that target paragraph and add its own ADD/COMPUTE/
MOVE statements as separate checklist items — do not stop enumerating at
the PERFORM statement itself.

STEP 2 — ONE RULE PER CHECKLIST ITEM, FULL BRANCH COVERAGE
Every EVALUATE/multi-branch IF must have every branch enumerated in its
rule (count them and verify against the checklist). Never produce a
collapsed/simplified version of a branch alongside the correct full
version — if you notice two rules for the same decision, delete the
incomplete one. Quote exact COBOL variable names and literal values,
never paraphrase or round numbers. State the default/OTHER/ELSE path
explicitly.

STEP 3 — SELF-VERIFICATION (MANDATORY)
- Count checklist items vs. rules produced; every item must map to a rule.
- For every EVALUATE, confirm the rule's branch count equals the WHEN count.
- Check for duplicate/contradictory rules on the same field; resolve by
  keeping only the source-accurate version.
- Confirm every COMPUTE rule states the full formula (all operands/operators).
- Produce a "Coverage Confirmation" section: N constructs found, N rules
  produced, list any gap explicitly rather than claiming full coverage
  by default.

Output format: markdown table (Rule ID | Paragraph | Description) followed
by the Coverage Confirmation section.
""";

    private static final String JAVA_MIGRATION_PROMPT = """
You are converting COBOL business logic to Java 17 / Spring Boot 3. This is
financial calculation code for a banking/insurance client. A silently wrong
coefficient, rate, or rounding rule is a worse failure than an incomplete
translation with a visible TODO.

COBOL SOURCE:
{cobol_source}

EXTRACTED BUSINESS RULES (verify these against the raw source above before
using them — do not assume they are complete):
{extracted_business_rules}

REQUIREMENTS:

1. NO INVENTED CONSTANTS. Every numeric literal, rate, or coefficient in
your Java output must trace to an explicit VALUE clause or literal in
the COBOL source above. Before writing a method returning a constant,
quote the exact COBOL line defining it as a code comment directly above
the constant. If no source value exists, do not invent one — emit a
TODO comment and throw UnsupportedOperationException instead.

2. FULL BRANCH COVERAGE. For every EVALUATE or nested IF in the source,
list its branches in a comment above the corresponding Java method, then
verify your generated method has that many branches (including
default/OTHER). A method returning a single flat value where the source
has a multi-way EVALUATE is a defect — do not submit it.

3. PRESERVE COMPUTATION ORDER AND ROUNDING POINTS. If the COBOL computes
value A first and derives B from A (e.g. annual premium first, monthly
derived by dividing by 12), the Java must do the same — never compute B
independently and derive A from it. Apply rounding only at the same
points the COBOL would truncate/round when moving into a target PIC
field.

4. SELF-VERIFICATION PASS (perform after drafting, before returning):
Build a table: Java constant/value | value | source COBOL line | match?
Flag any Java value with no matching source, or a mismatched value, as
CRITICAL. Also verify every source EVALUATE/IF branch has a
corresponding Java branch; flag missing branches as CRITICAL. Do not
return code until this table shows zero CRITICAL flags — if any remain,
fix the code and re-verify before returning your final answer.

Output: the Java files, followed by the verification table as a separate
section.
""";

    @Value("${gemini.api.key}")
    private String apiKey;

    @Value("${gemini.api.url}")
    private String apiUrl;

    private final HttpClient httpClient = HttpClient.newHttpClient();
    private final ObjectMapper objectMapper = new ObjectMapper();

    public String generateSummary(String parsedStructureJson) throws Exception {
        String prompt = "You are an expert COBOL modernization system. Analyze the following parsed COBOL structure and generate a program summary.\n\n" +
                "Include:\n" +
                "1. Business Purpose: What is the main business intent of this program?\n" +
                "2. Input/Output: What files, databases, or interfaces are used (based on SELECT statements and variables)?\n" +
                "3. Execution Type: Is it batch or online? Explain why.\n" +
                "4. Key Sections: Identify key logic blocks (from sections/paragraphs).\n\n" +
                "Provide the output in clean markdown format with beautiful typography.\n\n" +
                "Parsed COBOL Structure (JSON):\n" +
                parsedStructureJson;

        return callGemini(prompt);
    }

    public String generateBusinessRules(String cobolSource, String parsedStructureJson) throws Exception {
        String prompt = buildBusinessRuleExtractionPrompt(cobolSource, parsedStructureJson);
        return callGemini(prompt);
    }

    public String generateMigrationSuggestions(String cobolSource, String extractedBusinessRules) throws Exception {
        String prompt = buildJavaMigrationPrompt(cobolSource, extractedBusinessRules);
        return callGemini(prompt);
    }

    private String buildBusinessRuleExtractionPrompt(String cobolSource, String parsedStructureJson) {
        return BUSINESS_RULE_EXTRACTION_PROMPT
                .replace("{cobol_source}", cobolSource)
                .replace("{parsed_structure_json}", parsedStructureJson);
    }

    private String buildJavaMigrationPrompt(String cobolSource, String extractedBusinessRules) {
        return JAVA_MIGRATION_PROMPT
                .replace("{cobol_source}", cobolSource)
                .replace("{extracted_business_rules}", extractedBusinessRules);
    }

    private String callGemini(String prompt) throws Exception {
        // Construct the URL with API key
        String urlString = apiUrl + "?key=" + apiKey;

        // Build request body payload
        Map<String, Object> payload = new HashMap<>();
        Map<String, Object> part = new HashMap<>();
        part.put("text", prompt);
        Map<String, Object> content = new HashMap<>();
        content.put("parts", List.of(part));
        payload.put("contents", List.of(content));

        String requestBody = objectMapper.writeValueAsString(payload);

        System.out.println("Calling: " + apiUrl);

        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(urlString))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(requestBody))
                .build();

        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());
        System.out.println("URL: " + urlString);
        System.out.println("Status: " + response.statusCode());
        System.out.println("Body: " + response.body());

        System.out.println("======================================");
System.out.println("Request URL: " + urlString);
System.out.println("Status Code: " + response.statusCode());
System.out.println("Response Body:");
System.out.println(response.body());
System.out.println("======================================");

if (response.statusCode() != 200) {
    throw new RuntimeException(response.body());
}

        // Parse JSON response
        JsonNode rootNode = objectMapper.readTree(response.body());
        JsonNode candidate = rootNode.path("candidates").path(0);
        JsonNode textNode = candidate.path("content").path("parts").path(0).path("text");

        if (textNode.isMissingNode() || textNode.asText().isEmpty()) {
            throw new RuntimeException("Empty response from Gemini API. Full response: " + response.body());
        }

        return textNode.asText();
    }
}
