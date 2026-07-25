package com.legacybridge.insprem;

// ============================================================
//  InspremService.java
//  Translated from: INSPREM.cbl (Sakura Seimei Hoken K.K.)
//  Original date:   2024-04-01
//  Translator note: Every numeric constant is cited to the
//  exact COBOL line that defines it. No values were invented.
// ============================================================

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Life Insurance Premium Calculation Service
 * (Seimei Hoken Premium Calculation – INSPREM.cbl)
 *
 * <p>Computes annual and monthly insurance premiums for a given policy record.
 * Mirrors the logic of the CALCULATE-HOKEN-RYO paragraph exactly.
 *
 * <h3>Pre-translation audit summary</h3>
 * <ul>
 *   <li>13 numeric constants – all traced to explicit COBOL VALUE / MOVE literals.</li>
 *   <li>EVALUATE KY-HOKEN-SHUBETSU: 4 branches (WHEN 01, 02, 03, OTHER) – all present.</li>
 *   <li>Nested IF KY-NENREI: 3 branches (&lt;30, 30–49, &ge;50) – all present.</li>
 *   <li>COMPUTE order: annual (WS-NENGAKU-RYO) computed first; monthly
 *       (WS-GETSUGAKU-RYO) derived from the already-rounded annual value.</li>
 *   <li>Rounding: applied only at the two PIC field boundaries (9(09)V99 and 9(07)V99)
 *       using FLOOR (truncation) because neither COMPUTE carries a ROUNDED clause.</li>
 * </ul>
 */
public class InspremService {

    // ----------------------------------------------------------------
    // Constants – each value is sourced from WORKING-STORAGE VALUE clauses
    // or explicit MOVE literals.  No values were invented.
    // ----------------------------------------------------------------

    /**
     * Base premium rate (Kihon Ryoritsu).
     * Source COBOL line 90:
     *   {@code 05 WS-KIHON-RYORITSU  PIC 9V9999 VALUE 0.0250.}
     */
    private static final BigDecimal KIHON_RYORITSU = new BigDecimal("0.0250");

    /**
     * Insurance type coefficient – type "01" (Shuushin / Whole Life).
     * Source COBOL line 151:
     *   {@code MOVE 1.2000 TO WS-SHUBETSU-KEISU}
     */
    private static final BigDecimal SHUBETSU_KEISU_01 = new BigDecimal("1.2000");

    /**
     * Insurance type coefficient – type "02" (Iryou / Medical).
     * Source COBOL line 153:
     *   {@code MOVE 1.5000 TO WS-SHUBETSU-KEISU}
     */
    private static final BigDecimal SHUBETSU_KEISU_02 = new BigDecimal("1.5000");

    /**
     * Insurance type coefficient – type "03" (Gakushi / Education).
     * Source COBOL line 155:
     *   {@code MOVE 0.8000 TO WS-SHUBETSU-KEISU}
     */
    private static final BigDecimal SHUBETSU_KEISU_03 = new BigDecimal("0.8000");

    /**
     * Insurance type coefficient – WHEN OTHER fallback.
     * Source COBOL line 157:
     *   {@code MOVE 1.0000 TO WS-SHUBETSU-KEISU}
     */
    private static final BigDecimal SHUBETSU_KEISU_OTHER = new BigDecimal("1.0000");

    /**
     * Age coefficient – age &lt; 30.
     * Source COBOL line 161:
     *   {@code MOVE 0.9000 TO WS-NENREI-KEISU}
     */
    private static final BigDecimal NENREI_KEISU_YOUNG = new BigDecimal("0.9000");

    /**
     * Age coefficient – age &ge; 30 and &lt; 50.
     * Source COBOL line 164:
     *   {@code MOVE 1.1000 TO WS-NENREI-KEISU}
     */
    private static final BigDecimal NENREI_KEISU_MIDDLE = new BigDecimal("1.1000");

    /**
     * Age coefficient – age &ge; 50.
     * Source COBOL line 166:
     *   {@code MOVE 1.4000 TO WS-NENREI-KEISU}
     */
    private static final BigDecimal NENREI_KEISU_SENIOR = new BigDecimal("1.4000");

    /**
     * Monthly divisor.
     * Source COBOL line 175:
     *   {@code COMPUTE WS-GETSUGAKU-RYO = WS-NENGAKU-RYO / 12}
     */
    private static final BigDecimal MONTHLY_DIVISOR = new BigDecimal("12");

    // ----------------------------------------------------------------
    // Result record – mirrors RESULT-RECORD (COBOL lines 67–72)
    // ----------------------------------------------------------------

    /**
     * Holds the output of a single premium calculation, matching the
     * HOKEN-RESULT-FILE result record fields.
     */
    public static class PremiumResult {
        /**
         * RS-NENGAKU-HOKEN-RYO  PIC 9(09)V99 – Annual premium.
         * Precision: 2 decimal places (matches receiving PIC field).
         */
        public final BigDecimal nengakuHokenRyo;

        /**
         * RS-GETSUGAKU-HOKEN-RYO  PIC 9(07)V99 – Monthly premium.
         * Precision: 2 decimal places (matches receiving PIC field).
         */
        public final BigDecimal getsugakuHokenRyo;

        public PremiumResult(BigDecimal nengakuHokenRyo, BigDecimal getsugakuHokenRyo) {
            this.nengakuHokenRyo   = nengakuHokenRyo;
            this.getsugakuHokenRyo = getsugakuHokenRyo;
        }

        @Override
        public String toString() {
            return "PremiumResult{"
                    + "nengakuHokenRyo=" + nengakuHokenRyo
                    + ", getsugakuHokenRyo=" + getsugakuHokenRyo
                    + "}";
        }
    }

    // ----------------------------------------------------------------
    // Main calculation – mirrors CALCULATE-HOKEN-RYO (COBOL lines 148–175)
    // ----------------------------------------------------------------

    /**
     * Calculate insurance premium for a single policy record.
     *
     * <h4>EVALUATE branch table – KY-HOKEN-SHUBETSU (COBOL lines 149–158)</h4>
     * <pre>
     * | COBOL condition | COBOL action              | Java                              |
     * |-----------------|---------------------------|-----------------------------------|
     * | WHEN "01"       | MOVE 1.2000 WS-SHUB-KEISU | shubetsuKeisu = 1.2000  (line 151)|
     * | WHEN "02"       | MOVE 1.5000 WS-SHUB-KEISU | shubetsuKeisu = 1.5000  (line 153)|
     * | WHEN "03"       | MOVE 0.8000 WS-SHUB-KEISU | shubetsuKeisu = 0.8000  (line 155)|
     * | WHEN OTHER      | MOVE 1.0000 WS-SHUB-KEISU | shubetsuKeisu = 1.0000  (line 157)|
     * </pre>
     *
     * <h4>Nested IF branch table – KY-NENREI (COBOL lines 160–168)</h4>
     * <pre>
     * | COBOL condition      | COBOL action              | Java                              |
     * |----------------------|---------------------------|-----------------------------------|
     * | KY-NENREI &lt; 30   | MOVE 0.9000 WS-NEN-KEISU  | nenreiKeisu = 0.9000   (line 161) |
     * | KY-NENREI &gt;= 30  |                           |                                   |
     * |   AND &lt; 50       | MOVE 1.1000 WS-NEN-KEISU  | nenreiKeisu = 1.1000   (line 164) |
     * | KY-NENREI &gt;= 50  | MOVE 1.4000 WS-NEN-KEISU  | nenreiKeisu = 1.4000   (line 166) |
     * </pre>
     *
     * @param kyHokenKin      KY-HOKEN-KIN       PIC 9(09)V99 COMP-3  (COBOL line 47)
     * @param kyHokenShubetsu KY-HOKEN-SHUBETSU  PIC X(02)            (COBOL line 45)
     * @param kyNenrei        KY-NENREI           PIC 9(03)            (COBOL line 50)
     * @return PremiumResult containing annual and monthly premium amounts
     */
    public PremiumResult calculateHokenRyo(
            BigDecimal kyHokenKin,
            String kyHokenShubetsu,
            int kyNenrei) {

        // ── Step 1: Resolve SHUBETSU-KEISU ────────────────────────────────
        // EVALUATE KY-HOKEN-SHUBETSU (COBOL lines 149–158)
        // All 4 branches are mandatory per pre-translation audit.

        final BigDecimal shubetsuKeisu;
        switch (kyHokenShubetsu) {
            case "01":
                // Source: COBOL line 151 – MOVE 1.2000 TO WS-SHUBETSU-KEISU
                shubetsuKeisu = SHUBETSU_KEISU_01;
                break;
            case "02":
                // Source: COBOL line 153 – MOVE 1.5000 TO WS-SHUBETSU-KEISU
                shubetsuKeisu = SHUBETSU_KEISU_02;
                break;
            case "03":
                // Source: COBOL line 155 – MOVE 0.8000 TO WS-SHUBETSU-KEISU
                shubetsuKeisu = SHUBETSU_KEISU_03;
                break;
            default:
                // WHEN OTHER – Source: COBOL line 157 – MOVE 1.0000 TO WS-SHUBETSU-KEISU
                shubetsuKeisu = SHUBETSU_KEISU_OTHER;
                break;
        }

        // ── Step 2: Resolve NENREI-KEISU ─────────────────────────────────
        // Nested IF KY-NENREI (COBOL lines 160–168)
        // All 3 branches are mandatory per pre-translation audit.

        final BigDecimal nenreiKeisu;
        if (kyNenrei < 30) {
            // Source: COBOL lines 160–161
            //   IF KY-NENREI < 30 / MOVE 0.9000 TO WS-NENREI-KEISU
            nenreiKeisu = NENREI_KEISU_YOUNG;
        } else if (kyNenrei < 50) {
            // Source: COBOL lines 163–164
            //   ELSE / IF KY-NENREI < 50 / MOVE 1.1000 TO WS-NENREI-KEISU
            nenreiKeisu = NENREI_KEISU_MIDDLE;
        } else {
            // Source: COBOL lines 165–166
            //   ELSE / MOVE 1.4000 TO WS-NENREI-KEISU
            nenreiKeisu = NENREI_KEISU_SENIOR;
        }

        // ── Step 3: Compute ANNUAL premium (WS-NENGAKU-RYO) ─────────────
        // Source: COBOL lines 170–172:
        //   COMPUTE WS-NENGAKU-RYO =
        //       KY-HOKEN-KIN * WS-KIHON-RYORITSU
        //       * WS-SHUBETSU-KEISU * WS-NENREI-KEISU
        //
        // Rounding point: WS-NENGAKU-RYO is PIC 9(09)V99 → 2 decimal places.
        // COBOL COMPUTE on line 170 does NOT carry a ROUNDED clause.
        // COBOL without ROUNDED truncates toward zero → RoundingMode.FLOOR.

        final BigDecimal wsNengakuRyo = kyHokenKin
                .multiply(KIHON_RYORITSU)   // COBOL line 90:  VALUE 0.0250
                .multiply(shubetsuKeisu)    // COBOL lines 151/153/155/157
                .multiply(nenreiKeisu)      // COBOL lines 161/164/166
                // Truncate to PIC 9(09)V99 precision – no ROUNDED on COBOL line 170
                .setScale(2, RoundingMode.FLOOR);

        // ── Step 4: Derive MONTHLY premium FROM already-rounded annual ────
        // Source: COBOL lines 174–175:
        //   COMPUTE WS-GETSUGAKU-RYO = WS-NENGAKU-RYO / 12
        //
        // CRITICAL: the divisor input is wsNengakuRyo (already truncated to 2dp).
        // Monthly must NOT be derived independently from raw inputs.
        // Rounding point: WS-GETSUGAKU-RYO is PIC 9(07)V99 → 2 decimal places.
        // COBOL COMPUTE on line 174 does NOT carry a ROUNDED clause → FLOOR.

        final BigDecimal wsGetsugakuRyo = wsNengakuRyo
                .divide(MONTHLY_DIVISOR, 2, RoundingMode.FLOOR);
        //      ^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^^
        //      Divisor source: COBOL line 175 / 12
        //      Precision:      PIC 9(07)V99 → 2 dp, no ROUNDED → FLOOR

        return new PremiumResult(wsNengakuRyo, wsGetsugakuRyo);
    }

    // ----------------------------------------------------------------
    // Error record – mirrors WRITE-ERROR-RECORD (COBOL lines 185–190)
    // ----------------------------------------------------------------

    /**
     * Immutable error record mirroring the WRITE-ERROR-RECORD paragraph
     * (COBOL lines 185–190).  All string literals are sourced directly from
     * the COBOL source; none were invented.
     */
    public static class ErrorRecord {

        /** ER-KEIYAKU-BANGO  PIC X(10) – the contract number that caused the error */
        public final String keiyakuBango;

        /**
         * ER-ERROR-CODE  PIC X(04).
         * Source: COBOL line 188 – {@code MOVE "E001" TO ER-ERROR-CODE}
         */
        public final String errorCode;

        /**
         * ER-ERROR-MESSAGE  PIC X(60).
         * Source: COBOL line 189 – {@code MOVE "KOKYAKU MASTER NOT FOUND" TO ER-ERROR-MESSAGE}
         */
        public final String errorMessage;

        /**
         * @param keiyakuBango KY-KEIYAKU-BANGO (PIC X(10)) of the failed record
         */
        public ErrorRecord(String keiyakuBango) {
            this.keiyakuBango = keiyakuBango;
            // Source: COBOL line 188 – MOVE "E001" TO ER-ERROR-CODE
            this.errorCode    = "E001";
            // Source: COBOL line 189 – MOVE "KOKYAKU MASTER NOT FOUND" TO ER-ERROR-MESSAGE
            this.errorMessage = "KOKYAKU MASTER NOT FOUND";
        }

        @Override
        public String toString() {
            return "ErrorRecord{"
                    + "keiyakuBango='" + keiyakuBango + '\''
                    + ", errorCode='" + errorCode + '\''
                    + ", errorMessage='" + errorMessage + '\''
                    + "}";
        }
    }
}
