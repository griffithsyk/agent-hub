package com.platform.agenthub.model.trade;

import com.fasterxml.jackson.annotation.JsonProperty;

public class CommercialInvoice {

    @JsonProperty("seller_name")
    private final String sellerName;
    @JsonProperty("buyer_name")
    private final String buyerName;
    @JsonProperty("invoice_no")
    private final String invoiceNo;
    @JsonProperty("invoice_date")
    private final String invoiceDate;
    @JsonProperty("total_amount")
    private final Double totalAmount;
    @JsonProperty("currency")
    private final String currency;
    @JsonProperty("total_quantity")
    private final Integer totalQuantity;
    @JsonProperty("port_of_loading")
    private final String portOfLoading;
    @JsonProperty("port_of_discharge")
    private final String portOfDischarge;
    @JsonProperty("goods_description")
    private final String goodsDescription;

    public CommercialInvoice(@JsonProperty("seller_name") String sellerName,
                             @JsonProperty("buyer_name") String buyerName,
                             @JsonProperty("invoice_no") String invoiceNo,
                             @JsonProperty("invoice_date") String invoiceDate,
                             @JsonProperty("total_amount") Double totalAmount,
                             @JsonProperty("currency") String currency,
                             @JsonProperty("total_quantity") Integer totalQuantity,
                             @JsonProperty("port_of_loading") String portOfLoading,
                             @JsonProperty("port_of_discharge") String portOfDischarge,
                             @JsonProperty("goods_description") String goodsDescription) {
        this.sellerName = sellerName;
        this.buyerName = buyerName;
        this.invoiceNo = invoiceNo;
        this.invoiceDate = invoiceDate;
        this.totalAmount = totalAmount;
        this.currency = currency;
        this.totalQuantity = totalQuantity;
        this.portOfLoading = portOfLoading;
        this.portOfDischarge = portOfDischarge;
        this.goodsDescription = goodsDescription;
    }

    public String getSellerName() { return sellerName; }
    public String getBuyerName() { return buyerName; }
    public String getInvoiceNo() { return invoiceNo; }
    public String getInvoiceDate() { return invoiceDate; }
    public Double getTotalAmount() { return totalAmount; }
    public String getCurrency() { return currency; }
    public Integer getTotalQuantity() { return totalQuantity; }
    public String getPortOfLoading() { return portOfLoading; }
    public String getPortOfDischarge() { return portOfDischarge; }
    public String getGoodsDescription() { return goodsDescription; }
}
