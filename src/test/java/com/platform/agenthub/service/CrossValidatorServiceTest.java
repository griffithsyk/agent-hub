package com.platform.agenthub.service;

import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.model.trade.CommercialInvoice;
import com.platform.agenthub.model.trade.VerificationMismatch;
import com.platform.agenthub.model.trade.VerificationReport;
import org.junit.Test;

import java.util.List;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

public class CrossValidatorServiceTest {

    private final CrossValidatorService validator = new CrossValidatorService();

    private static final String SESSION_ID = "session-test-001";

    private CommercialInvoice defaultInvoice() {
        return new CommercialInvoice(
                "SHANGHAI IMPORT & EXPORT CO., LTD.",
                "GLOBAL TRADING GMBH",
                "INV-2024-001",
                "2024-11-15",
                52800.00,
                "USD",
                200,
                "SHANGHAI",
                "HAMBURG",
                "ELECTRONIC COMPONENTS"
        );
    }

    private BillOfLading defaultBl() {
        return new BillOfLading(
                "BL-2024-001",
                "SHANGHAI IMPORT & EXPORT CO., LTD.",
                "GLOBAL TRADING GMBH",
                "GLOBAL TRADING GMBH",
                "VESSEL-001",
                "SHANGHAI",
                "HAMBURG",
                200,
                "ELECTRONIC COMPONENTS",
                12500.0,
                "45 CBM"
        );
    }

    // --- 规则 1: 收发货人一致性 ---

    @Test
    public void sellerMatchesShipper_passes() {
        CommercialInvoice invoice = defaultInvoice();
        BillOfLading bl = defaultBl();

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isTrue();
        assertThat(report.getMismatches()).isEmpty();
    }

    @Test
    public void sellerDiffersFromShipper_recordsMismatch() {
        CommercialInvoice invoice = defaultInvoice();
        BillOfLading bl = new BillOfLading(
                "BL-2024-001", "DIFFERENT COMPANY LTD.", "GLOBAL TRADING GMBH",
                "GLOBAL TRADING GMBH", "VESSEL-001", "SHANGHAI", "HAMBURG",
                200, "ELECTRONIC COMPONENTS", 12500.0, "45 CBM"
        );

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isFalse();
        assertThat(report.getMismatches()).hasSize(1);
        VerificationMismatch mismatch = report.getMismatches().get(0);
        assertThat(mismatch.getRule()).isEqualTo("SELLER_SHIPPER_MATCH");
        assertThat(mismatch.getSeverity()).isEqualTo("HIGH");
    }

    @Test
    public void sellerMatchesShipperCaseInsensitive_passes() {
        CommercialInvoice invoice = defaultInvoice();
        BillOfLading bl = new BillOfLading(
                "BL-2024-001", "shanghai import & export co., ltd.", "GLOBAL TRADING GMBH",
                "GLOBAL TRADING GMBH", "VESSEL-001", "SHANGHAI", "HAMBURG",
                200, "ELECTRONIC COMPONENTS", 12500.0, "45 CBM"
        );

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isTrue();
    }

    // --- 规则 2: 数量校验 ---

    @Test
    public void equalQuantity_passes() {
        CommercialInvoice invoice = defaultInvoice();
        BillOfLading bl = defaultBl();

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isTrue();
    }

    @Test
    public void invoiceQuantityGreater_passes() {
        CommercialInvoice invoice = new CommercialInvoice(
                "SELLER", "BUYER", "INV-001", "2024-01-01",
                1000.0, "USD", 300, "SHANGHAI", "HAMBURG", "GOODS"
        );
        BillOfLading bl = new BillOfLading(
                "BL-001", "SELLER", "BUYER", "BUYER",
                "VESSEL", "SHANGHAI", "HAMBURG",
                200, "GOODS", 1000.0, "10 CBM"
        );

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isTrue();
    }

    @Test
    public void blQuantityExceedsInvoice_recordsMismatch() {
        CommercialInvoice invoice = defaultInvoice();
        BillOfLading bl = new BillOfLading(
                "BL-2024-001", "SHANGHAI IMPORT & EXPORT CO., LTD.", "GLOBAL TRADING GMBH",
                "GLOBAL TRADING GMBH", "VESSEL-001", "SHANGHAI", "HAMBURG",
                250, "ELECTRONIC COMPONENTS", 12500.0, "45 CBM"
        );

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isFalse();
        assertThat(report.getMismatches().stream()
                .anyMatch(m -> "QUANTITY_CHECK".equals(m.getRule()) && "HIGH".equals(m.getSeverity())))
                .isTrue();
    }

    // --- 规则 3: 起运港一致性 ---

    @Test
    public void differentPort_recordsMismatch() {
        CommercialInvoice invoice = defaultInvoice();
        BillOfLading bl = new BillOfLading(
                "BL-2024-001", "SHANGHAI IMPORT & EXPORT CO., LTD.", "GLOBAL TRADING GMBH",
                "GLOBAL TRADING GMBH", "VESSEL-001", "NINGBO", "HAMBURG",
                200, "ELECTRONIC COMPONENTS", 12500.0, "45 CBM"
        );

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isFalse();
        assertThat(report.getMismatches().stream()
                .anyMatch(m -> "PORT_OF_LOADING_MATCH".equals(m.getRule()) && "MEDIUM".equals(m.getSeverity())))
                .isTrue();
    }

    // --- 组合场景 ---

    @Test
    public void allRulesMismatch_recordsThreeMismatches() {
        CommercialInvoice invoice = new CommercialInvoice(
                "SELLER A", "BUYER B", "INV-001", "2024-01-01",
                1000.0, "USD", 100, "SHANGHAI", "HAMBURG", "GOODS"
        );
        BillOfLading bl = new BillOfLading(
                "BL-001", "SELLER B", "BUYER B", "BUYER B",
                "VESSEL", "NINGBO", "HAMBURG",
                150, "GOODS", 5000.0, "10 CBM"
        );

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.isPassed()).isFalse();
        assertThat(report.getMismatchCount()).isEqualTo(3);
        List<String> rules = report.getMismatches().stream()
                .map(VerificationMismatch::getRule).collect(Collectors.toList());
        assertThat(rules).containsExactlyInAnyOrder(
                "SELLER_SHIPPER_MATCH", "QUANTITY_CHECK", "PORT_OF_LOADING_MATCH");
    }

    @Test
    public void reportFieldsPopulatedCorrectly() {
        CommercialInvoice invoice = defaultInvoice();
        BillOfLading bl = defaultBl();

        VerificationReport report = validator.verify(SESSION_ID, invoice, bl);

        assertThat(report.getSessionId()).isEqualTo(SESSION_ID);
        assertThat(report.getInvoiceNo()).isEqualTo("INV-2024-001");
        assertThat(report.getBlNo()).isEqualTo("BL-2024-001");
        assertThat(report.isPassed()).isTrue();
        assertThat(report.getSummary()).contains("所有核验规则均通过");
    }
}
