package com.platform.agenthub.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.platform.agenthub.model.trade.BillOfLading;
import com.platform.agenthub.model.trade.CommercialInvoice;
import org.junit.Before;
import org.junit.Test;
import org.springframework.web.client.RestTemplate;

import static org.assertj.core.api.Assertions.assertThat;

public class VlmExtractorServiceTest {

    private VlmExtractorService service;

    @Before
    public void setUp() {
        RestTemplate restTemplate = new RestTemplate();
        ObjectMapper objectMapper = new ObjectMapper();
        service = new VlmExtractorService(restTemplate, objectMapper);
        try {
            java.lang.reflect.Field field = VlmExtractorService.class.getDeclaredField("mockMode");
            field.setAccessible(true);
            field.set(service, true);
        } catch (Exception e) {
            throw new RuntimeException("Failed to set mockMode", e);
        }
    }

    @Test
    public void extractInvoice_mockMode_returnsPresetData() {
        CommercialInvoice invoice = service.extractInvoice("any-url");

        assertThat(invoice).isNotNull();
        assertThat(invoice.getSellerName()).isEqualTo("SHANGHAI IMPORT & EXPORT CO., LTD.");
        assertThat(invoice.getBuyerName()).isEqualTo("GLOBAL TRADING GMBH");
        assertThat(invoice.getInvoiceNo()).isEqualTo("INV-2024-00158");
        assertThat(invoice.getTotalAmount()).isEqualTo(52800.00);
        assertThat(invoice.getCurrency()).isEqualTo("USD");
        assertThat(invoice.getTotalQuantity()).isEqualTo(200);
        assertThat(invoice.getPortOfLoading()).isEqualTo("SHANGHAI");
    }

    @Test
    public void extractBillOfLading_mockMode_returnsPresetData() {
        BillOfLading bl = service.extractBillOfLading("any-url");

        assertThat(bl).isNotNull();
        assertThat(bl.getBlNo()).isEqualTo("COSCO-SHA-2024-00789");
        assertThat(bl.getShipper()).isEqualTo("SHANGHAI IMPORT & EXPORT CO., LTD.");
        assertThat(bl.getConsignee()).isEqualTo("GLOBAL TRADING GMBH");
        assertThat(bl.getPortOfLoading()).isEqualTo("SHANGHAI");
        assertThat(bl.getTotalQuantity()).isEqualTo(200);
    }
}
