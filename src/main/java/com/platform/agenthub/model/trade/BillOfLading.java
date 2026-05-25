package com.platform.agenthub.model.trade;

import com.fasterxml.jackson.annotation.JsonProperty;

public class BillOfLading {

    @JsonProperty("bl_no")
    private final String blNo;
    @JsonProperty("shipper")
    private final String shipper;
    @JsonProperty("consignee")
    private final String consignee;
    @JsonProperty("notify_party")
    private final String notifyParty;
    @JsonProperty("vessel_name")
    private final String vesselName;
    @JsonProperty("port_of_loading")
    private final String portOfLoading;
    @JsonProperty("port_of_discharge")
    private final String portOfDischarge;
    @JsonProperty("total_quantity")
    private final Integer totalQuantity;
    @JsonProperty("goods_description")
    private final String goodsDescription;
    @JsonProperty("gross_weight")
    private final Double grossWeight;
    @JsonProperty("measurement")
    private final String measurement;

    public BillOfLading(@JsonProperty("bl_no") String blNo,
                        @JsonProperty("shipper") String shipper,
                        @JsonProperty("consignee") String consignee,
                        @JsonProperty("notify_party") String notifyParty,
                        @JsonProperty("vessel_name") String vesselName,
                        @JsonProperty("port_of_loading") String portOfLoading,
                        @JsonProperty("port_of_discharge") String portOfDischarge,
                        @JsonProperty("total_quantity") Integer totalQuantity,
                        @JsonProperty("goods_description") String goodsDescription,
                        @JsonProperty("gross_weight") Double grossWeight,
                        @JsonProperty("measurement") String measurement) {
        this.blNo = blNo;
        this.shipper = shipper;
        this.consignee = consignee;
        this.notifyParty = notifyParty;
        this.vesselName = vesselName;
        this.portOfLoading = portOfLoading;
        this.portOfDischarge = portOfDischarge;
        this.totalQuantity = totalQuantity;
        this.goodsDescription = goodsDescription;
        this.grossWeight = grossWeight;
        this.measurement = measurement;
    }

    public String getBlNo() { return blNo; }
    public String getShipper() { return shipper; }
    public String getConsignee() { return consignee; }
    public String getNotifyParty() { return notifyParty; }
    public String getVesselName() { return vesselName; }
    public String getPortOfLoading() { return portOfLoading; }
    public String getPortOfDischarge() { return portOfDischarge; }
    public Integer getTotalQuantity() { return totalQuantity; }
    public String getGoodsDescription() { return goodsDescription; }
    public Double getGrossWeight() { return grossWeight; }
    public String getMeasurement() { return measurement; }
}
