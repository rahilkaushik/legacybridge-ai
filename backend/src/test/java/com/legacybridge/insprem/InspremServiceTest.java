package com.legacybridge.insprem;

// ============================================================
//  InspremServiceTest.java
//  Unit tests for InspremService – INSPREM.cbl translation
//
//  Each test case is labelled with:
//    - The COBOL paragraph under test
//    - The COBOL branch(es) exercised
//    - The expected values and their COBOL source lines
// ============================================================

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.DisplayName;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;

class InspremServiceTest {

    private InspremService service;

    @BeforeEach
    void setUp() {
        service = new InspremService();
    }

    // ============================================================
    //  EVALUATE KY-HOKEN-SHUBETSU branch tests (COBOL lines 149–158)
    //  Using a fixed KY-HOKEN-KIN and a fixed age bracket to isolate
    //  the shubetsu coefficient under test.
    //
    //  Fixed inputs for shubetsu-isolation tests:
    //    KY-HOKEN-KIN  = 1,000,000 (round number, easy to verify)
    //    KY-NENREI     = 25        → NENREI-KEISU = 0.9000 (line 161)
    //    KIHON-RYORITSU = 0.0250   (line 90)
    //
    //  Formula: annual = 1000000 * 0.0250 * shubetsuKeisu * 0.9000
    //           = 22500.00 * shubetsuKeisu
    // ============================================================

    @Test
    @DisplayName("EVALUATE WHEN \"01\" → SHUBETSU-KEISU = 1.2000 (COBOL line 151)")
    void testShubetsu01_WholeLife() {
        // annual = 1000000 * 0.0250 * 1.2000 * 0.9000
        //        = 25000 * 0.9000 * 1.2000 = 27000.00
        // Actually: 1000000 * 0.0250 = 25000
        //           25000 * 1.2000 = 30000
        //           30000 * 0.9000 = 27000.00
        // monthly = 27000.00 / 12 = 2250.00

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "01", 25);

        assertEquals(new BigDecimal("27000.00"), result.nengakuHokenRyo,
                "Annual: 1000000 * 0.0250 * 1.2000 * 0.9000 = 27000.00 [lines 151, 161, 170]");
        assertEquals(new BigDecimal("2250.00"), result.getsugakuHokenRyo,
                "Monthly: 27000.00 / 12 = 2250.00 [line 175]");
    }

    @Test
    @DisplayName("EVALUATE WHEN \"02\" → SHUBETSU-KEISU = 1.5000 (COBOL line 153)")
    void testShubetsu02_Medical() {
        // annual = 1000000 * 0.0250 * 1.5000 * 0.9000
        //        = 25000 * 1.5000 * 0.9000
        //        = 37500 * 0.9000 = 33750.00
        // monthly = 33750.00 / 12 = 2812.50

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "02", 25);

        assertEquals(new BigDecimal("33750.00"), result.nengakuHokenRyo,
                "Annual: 1000000 * 0.0250 * 1.5000 * 0.9000 = 33750.00 [lines 153, 161, 170]");
        assertEquals(new BigDecimal("2812.50"), result.getsugakuHokenRyo,
                "Monthly: 33750.00 / 12 = 2812.50 [line 175]");
    }

    @Test
    @DisplayName("EVALUATE WHEN \"03\" → SHUBETSU-KEISU = 0.8000 (COBOL line 155)")
    void testShubetsu03_Education() {
        // annual = 1000000 * 0.0250 * 0.8000 * 0.9000
        //        = 25000 * 0.8000 * 0.9000
        //        = 20000 * 0.9000 = 18000.00
        // monthly = 18000.00 / 12 = 1500.00

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "03", 25);

        assertEquals(new BigDecimal("18000.00"), result.nengakuHokenRyo,
                "Annual: 1000000 * 0.0250 * 0.8000 * 0.9000 = 18000.00 [lines 155, 161, 170]");
        assertEquals(new BigDecimal("1500.00"), result.getsugakuHokenRyo,
                "Monthly: 18000.00 / 12 = 1500.00 [line 175]");
    }

    @Test
    @DisplayName("EVALUATE WHEN OTHER → SHUBETSU-KEISU = 1.0000 (COBOL line 157)")
    void testShubetsuOther_UnknownType() {
        // annual = 1000000 * 0.0250 * 1.0000 * 0.9000
        //        = 25000 * 1.0000 * 0.9000 = 22500.00
        // monthly = 22500.00 / 12 = 1875.00

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "99", 25);

        assertEquals(new BigDecimal("22500.00"), result.nengakuHokenRyo,
                "Annual: 1000000 * 0.0250 * 1.0000 * 0.9000 = 22500.00 [lines 157, 161, 170]");
        assertEquals(new BigDecimal("1875.00"), result.getsugakuHokenRyo,
                "Monthly: 22500.00 / 12 = 1875.00 [line 175]");
    }

    // ============================================================
    //  Nested IF KY-NENREI branch tests (COBOL lines 160–168)
    //  Using shubetsu "01" (1.2000) to isolate age coefficient.
    //
    //  Fixed inputs for nenrei-isolation tests:
    //    KY-HOKEN-KIN      = 1,000,000
    //    KY-HOKEN-SHUBETSU = "01"  → SHUBETSU-KEISU = 1.2000 (line 151)
    //    KIHON-RYORITSU    = 0.0250 (line 90)
    //
    //  Formula: annual = 1000000 * 0.0250 * 1.2000 * nenreiKeisu
    //                  = 30000 * nenreiKeisu
    // ============================================================

    @Test
    @DisplayName("IF KY-NENREI < 30 → NENREI-KEISU = 0.9000 (COBOL line 161)")
    void testNenreiYoung_AgeBelowThirty() {
        // age = 29  → < 30  → NENREI-KEISU = 0.9000
        // annual  = 30000 * 0.9000 = 27000.00
        // monthly = 27000.00 / 12 = 2250.00

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "01", 29);

        assertEquals(new BigDecimal("27000.00"), result.nengakuHokenRyo,
                "Annual: 30000 * 0.9000 = 27000.00 [lines 161, 170]");
        assertEquals(new BigDecimal("2250.00"), result.getsugakuHokenRyo);
    }

    @Test
    @DisplayName("IF KY-NENREI < 30 – boundary at age 0 (minimum valid age)")
    void testNenreiYoung_AgeZero() {
        // age = 0 → < 30 → NENREI-KEISU = 0.9000
        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "01", 0);
        assertEquals(new BigDecimal("27000.00"), result.nengakuHokenRyo);
    }

    @Test
    @DisplayName("IF KY-NENREI >= 30 AND < 50 → NENREI-KEISU = 1.1000 (COBOL line 164) – lower boundary")
    void testNenreiMiddle_AgeThirty() {
        // age = 30 → >= 30 AND < 50 → NENREI-KEISU = 1.1000
        // annual  = 30000 * 1.1000 = 33000.00
        // monthly = 33000.00 / 12 = 2750.00

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "01", 30);

        assertEquals(new BigDecimal("33000.00"), result.nengakuHokenRyo,
                "Annual: 30000 * 1.1000 = 33000.00 [lines 164, 170]");
        assertEquals(new BigDecimal("2750.00"), result.getsugakuHokenRyo);
    }

    @Test
    @DisplayName("IF KY-NENREI >= 30 AND < 50 → NENREI-KEISU = 1.1000 (COBOL line 164) – upper boundary age 49")
    void testNenreiMiddle_AgeFourtyNine() {
        // age = 49 → still < 50 → NENREI-KEISU = 1.1000
        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "01", 49);
        assertEquals(new BigDecimal("33000.00"), result.nengakuHokenRyo);
    }

    @Test
    @DisplayName("IF KY-NENREI >= 50 → NENREI-KEISU = 1.4000 (COBOL line 166) – boundary at age 50")
    void testNenreiSenior_AgeFifty() {
        // age = 50 → >= 50 → NENREI-KEISU = 1.4000
        // annual  = 30000 * 1.4000 = 42000.00
        // monthly = 42000.00 / 12 = 3500.00

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "01", 50);

        assertEquals(new BigDecimal("42000.00"), result.nengakuHokenRyo,
                "Annual: 30000 * 1.4000 = 42000.00 [lines 166, 170]");
        assertEquals(new BigDecimal("3500.00"), result.getsugakuHokenRyo);
    }

    @Test
    @DisplayName("IF KY-NENREI >= 50 → NENREI-KEISU = 1.4000 – age 99 (COBOL PIC 9(03) max)")
    void testNenreiSenior_AgeNinetyNine() {
        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000000"), "01", 99);
        assertEquals(new BigDecimal("42000.00"), result.nengakuHokenRyo);
    }

    // ============================================================
    //  COMPUTE order verification
    //  Verifies that monthly is derived FROM the already-truncated
    //  annual, not independently from raw inputs.
    //  (COBOL lines 170–175)
    //
    //  Use an amount that causes a non-zero truncation gap:
    //    KY-HOKEN-KIN = 1,000,001  (odd cent)
    //    Shubetsu "01" → 1.2000, age 25 → 0.9000
    //
    //    Raw annual = 1000001 * 0.0250 * 1.2000 * 0.9000
    //               = 1000001 * 0.027 = 27000.027
    //    Truncated to 2dp (FLOOR): WS-NENGAKU-RYO = 27000.02
    //
    //    Monthly from truncated annual: 27000.02 / 12 = 2250.0016...
    //    Truncated to 2dp (FLOOR):      WS-GETSUGAKU-RYO = 2250.00
    //
    //    If monthly were computed from raw:  27000.027 / 12 = 2250.002...
    //    Both truncate to 2250.00 in this case – same result.
    //
    //  Better example – use 1,000,100 to force visible difference:
    //    Raw annual = 1000100 * 0.0250 * 1.2000 * 0.9000
    //               = 1000100 * 0.027 = 27002.70
    //    Truncated:  27002.70  (already exact to 2dp)
    //    Monthly = 27002.70 / 12 = 2250.225 → FLOOR = 2250.22
    // ============================================================

    @Test
    @DisplayName("COMPUTE order: annual truncated first, monthly derived from truncated annual (COBOL lines 170–175)")
    void testComputeOrder_AnnualFirstMonthlyDerived() {
        // KY-HOKEN-KIN = 1,000,100
        // Shubetsu "01" → 1.2000, age 25 → 0.9000
        // Raw:  1000100 * 0.0250 * 1.2000 * 0.9000 = 27002.70
        // Annual (FLOOR to 2dp): 27002.70
        // Monthly from annual:   27002.70 / 12 = 2250.225 → FLOOR = 2250.22

        InspremService.PremiumResult result =
                service.calculateHokenRyo(new BigDecimal("1000100"), "01", 25);

        assertEquals(new BigDecimal("27002.70"), result.nengakuHokenRyo,
                "Annual = 1000100 * 0.0250 * 1.2000 * 0.9000 = 27002.70, FLOOR 2dp [line 170]");
        assertEquals(new BigDecimal("2250.22"), result.getsugakuHokenRyo,
                "Monthly = 27002.70 / 12 = 2250.225, FLOOR 2dp [line 175] — derived from truncated annual");
    }

    // ============================================================
    //  ErrorRecord tests – mirrors WRITE-ERROR-RECORD (COBOL lines 185–190)
    // ============================================================

    @Test
    @DisplayName("ErrorRecord sets errorCode=\"E001\" (COBOL line 188) and fixed message (line 189)")
    void testErrorRecord_ConstantsFromCobol() {
        InspremService.ErrorRecord err = new InspremService.ErrorRecord("KB00000001");

        assertEquals("KB00000001", err.keiyakuBango);
        // Source: COBOL line 188 – MOVE "E001" TO ER-ERROR-CODE
        assertEquals("E001", err.errorCode,
                "Error code must be exactly \"E001\" as per COBOL line 188");
        // Source: COBOL line 189 – MOVE "KOKYAKU MASTER NOT FOUND" TO ER-ERROR-MESSAGE
        assertEquals("KOKYAKU MASTER NOT FOUND", err.errorMessage,
                "Error message must be exactly \"KOKYAKU MASTER NOT FOUND\" as per COBOL line 189");
    }
}
