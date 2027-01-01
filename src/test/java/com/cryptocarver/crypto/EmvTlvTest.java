package com.cryptocarver.crypto;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
class EmvTlvTest {
 @Test void parsesKnownEmvTags() { var items=EmvTlv.parse("9F02060000000001005F2A020978"); assertEquals(2,items.size()); assertEquals("Amount, Authorised",items.get(0).name()); assertEquals("Transaction Currency Code",items.get(1).name()); }
 @Test void rejectsTruncatedValue() { assertThrows(IllegalArgumentException.class,()->EmvTlv.parse("9F02060000")); }
 @Test void interpretsKnownAmount() { assertEquals("amount minor units: 000000000100", EmvTlv.interpretation(EmvTlv.parse("9F0206000000000100").get(0))); }
 @Test void parsesCdolFields() { var dol=EmvTlv.parseDol("9F02069F1A029505"); assertEquals(3,dol.size()); assertEquals("9F02",dol.get(0).tag()); assertEquals(6,dol.get(0).length()); }
 @Test void buildsDolAndZeroFillsMissingFields() { assertEquals("00000000010009780000000000", EmvTlv.buildDol("9F02069F1A029505", java.util.Map.of("9F02","000000000100","9F1A","0978"))); }
 @Test void detailsDolZeroFillsAndIgnoresUnrequestedInputExplicitly() {
  var result=EmvTlv.buildDolDetailed("9F02069F1A02", java.util.Map.of("9F02","000000000100","9C","00"));
  assertEquals("0000000001000000",result.data()); assertTrue(result.fields().get(1).supplied()==false);
  assertTrue(result.warnings().stream().anyMatch(w -> w.contains("9F1A was not supplied"))); assertTrue(result.warnings().stream().anyMatch(w -> w.contains("9C was supplied")));
 }
 @Test void readsCurrencyAndCountryCodesAsBcd() {
  assertEquals("currency: EUR (978)", EmvTlv.interpretation(EmvTlv.parse("5F2A020978").get(0)));
  assertEquals("country: Spain (724)", EmvTlv.interpretation(EmvTlv.parse("9F1A020724").get(0)));
  assertEquals("currency: ISO 4217 numeric (036)", EmvTlv.interpretation(EmvTlv.parse("5F2A020036").get(0)));
  assertTrue(EmvTlv.transactionSummary(EmvTlv.analyze("9F02060000000010005F2A0209789F1A020724")).contains("EUR (978)"));
 }
 @Test void reportsCurrencyAndCountryCodesThatAreNotBcd() {
  assertEquals("currency: invalid BCD code", EmvTlv.interpretation(EmvTlv.parse("5F2A0203D2").get(0)));
  assertEquals("country: invalid BCD code", EmvTlv.interpretation(EmvTlv.parse("9F1A00").get(0)));
 }
 @Test void namesWhatACardSaysOfItselfAndAsksItForNoAmount() {
  String fci="6F1A840E315041592E5359532E4444463031A5088801025F2D02656E";
  var analysis=EmvTlv.analyze(fci); var flat=new java.util.ArrayList<EmvTlv.Item>();
  var left=new java.util.ArrayDeque<>(EmvTlv.parse(fci)); while(!left.isEmpty()) { var item=left.pop(); flat.add(item); left.addAll(item.children()); }
  assertEquals(java.util.List.of("File Control Information (FCI) Template","Dedicated File Name","FCI Proprietary Template","Short File Identifier (SFI)","Language Preference"), flat.stream().map(EmvTlv.Item::name).toList());
  assertEquals(java.util.List.of(), analysis.warnings()); assertFalse(EmvTlv.hasTransactionFields(analysis));
  assertEquals("language: en", EmvTlv.interpretation(EmvTlv.parse("5F2D02656E").get(0)));
  assertEquals(java.util.List.of(), EmvTlv.analyze("9F3602001F").warnings());
 }
 @Test void aTransactionWithoutItsAmountOrCryptogramStillSaysSo() {
  assertEquals(java.util.List.of("9F02 Amount, Authorised is not present","9F26 Application Cryptogram is not present"), EmvTlv.analyze("9A0324010195050000000000").warnings());
  assertEquals(java.util.List.of("9F26 Application Cryptogram is not present"), EmvTlv.analyze("7707" + "9F270180" + "9F3600").warnings().stream().filter(w -> w.startsWith("9F26")).toList());
 }
 @Test void interpretsApplicationLabel() { assertEquals("label: VISA", EmvTlv.interpretation(EmvTlv.parse("500456495341").get(0))); }
 @Test void summarizesTransactionFieldsAndFlagsLengthIssues() {
  var analysis=EmvTlv.analyze("9F02060000000001005F2A0209789A032401319F360200019F2701809F26081122334455667788");
  assertEquals(6,analysis.totalItems()); assertTrue(EmvTlv.transactionSummary(analysis).contains("ARQC")); assertTrue(analysis.warnings().isEmpty());
  assertTrue(EmvTlv.analyze("9F02050000000001").warnings().stream().anyMatch(w -> w.contains("commonly expects 6")));
 }
}
