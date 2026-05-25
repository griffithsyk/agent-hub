package com.platform.agenthub.service;

import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.model.trade.CommercialInvoice;
import com.platform.agenthub.model.trade.VerificationMismatch;
import com.platform.agenthub.model.trade.VerificationReport;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 核心业务逻辑：对商业发票与提单执行交叉核验。
 */
@Service
public class CrossValidatorService {

    private static final Logger log = LoggerFactory.getLogger(CrossValidatorService.class);

    private static final String SEVERITY_HIGH = "HIGH";
    private static final String SEVERITY_MEDIUM = "MEDIUM";

    public VerificationReport verify(String sessionId, CommercialInvoice invoice, BillOfLading bl) {
        log.info("开始交叉核验 sessionId={}, invoiceNo={}, blNo={}",
                sessionId, safe(invoice.getInvoiceNo()), safe(bl.getBlNo()));

        List<VerificationMismatch> mismatches = new ArrayList<>();

        checkSellerShipper(invoice, bl, mismatches);
        checkQuantity(invoice, bl, mismatches);
        checkPortOfLoading(invoice, bl, mismatches);

        boolean passed = mismatches.isEmpty();
        String summary = passed
                ? "所有核验规则均通过，未发现不符点。"
                : String.format("发现 %d 条不符点，其中 %d 条为 HIGH 级别。",
                        mismatches.size(),
                        mismatches.stream().filter(m -> SEVERITY_HIGH.equals(m.getSeverity())).count());

        log.info("核验完成 passed={}, mismatchCount={}", passed, mismatches.size());

        return new VerificationReport(
                sessionId,
                safe(invoice.getInvoiceNo()),
                safe(bl.getBlNo()),
                passed,
                mismatches.size(),
                Collections.unmodifiableList(new ArrayList<>(mismatches)),
                summary
        );
    }

    private void checkSellerShipper(CommercialInvoice invoice, BillOfLading bl,
                                     List<VerificationMismatch> mismatches) {
        String seller = normalize(invoice.getSellerName());
        String shipper = normalize(bl.getShipper());

        if (seller != null && shipper != null && !seller.equals(shipper)) {
            mismatches.add(new VerificationMismatch(
                    "SELLER_SHIPPER_MATCH",
                    "seller_name / shipper",
                    invoice.getSellerName(),
                    bl.getShipper(),
                    SEVERITY_HIGH,
                    "发票卖方与提单发货人不一致，存在贸易欺诈风险。"
            ));
            log.warn("不符点 [SELLER_SHIPPER_MATCH]: seller={}, shipper={}",
                    invoice.getSellerName(), bl.getShipper());
        }
    }

    private void checkQuantity(CommercialInvoice invoice, BillOfLading bl,
                                List<VerificationMismatch> mismatches) {
        Integer invQty = invoice.getTotalQuantity();
        Integer blQty = bl.getTotalQuantity();

        if (invQty != null && blQty != null && blQty > invQty) {
            mismatches.add(new VerificationMismatch(
                    "QUANTITY_CHECK",
                    "total_quantity",
                    String.valueOf(invQty),
                    String.valueOf(blQty),
                    SEVERITY_HIGH,
                    "提单数量(" + blQty + ")大于发票数量(" + invQty + ")，超量发货。"
            ));
            log.warn("不符点 [QUANTITY_CHECK]: invoiceQty={}, blQty={}", invQty, blQty);
        }
    }

    private void checkPortOfLoading(CommercialInvoice invoice, BillOfLading bl,
                                     List<VerificationMismatch> mismatches) {
        String invPort = normalize(invoice.getPortOfLoading());
        String blPort = normalize(bl.getPortOfLoading());

        if (invPort != null && blPort != null && !invPort.equals(blPort)) {
            mismatches.add(new VerificationMismatch(
                    "PORT_OF_LOADING_MATCH",
                    "port_of_loading",
                    invoice.getPortOfLoading(),
                    bl.getPortOfLoading(),
                    SEVERITY_MEDIUM,
                    "发票起运港(" + invoice.getPortOfLoading() + ")与提单起运港("
                            + bl.getPortOfLoading() + ")不一致。"
            ));
            log.warn("不符点 [PORT_OF_LOADING_MATCH]: invoicePort={}, blPort={}",
                    invoice.getPortOfLoading(), bl.getPortOfLoading());
        }
    }

    private static String normalize(String value) {
        return value == null ? null : value.trim().toUpperCase();
    }

    private static String safe(String value) {
        return value == null ? "UNKNOWN" : value;
    }
}
