package com.example.secureapp.utils

import com.example.secureapp.data.entity.Invoice
import com.example.secureapp.domain.model.InvoiceLine
import com.example.secureapp.domain.model.receivedPaise
import com.example.secureapp.domain.model.paymentSummary
import com.example.secureapp.domain.model.status
import com.example.secureapp.domain.model.StoreDetails
import kotlin.math.floor
import kotlin.math.roundToLong

/** Builds the A4 tax-invoice HTML (reference style) for a saved invoice. */
object InvoiceHtml {

    fun invoiceNumber(invoice: Invoice): String {
        val year = invoice.date.take(4).ifBlank { "0000" }
        return "INV-$year-${invoice.id.toString().padStart(3, '0')}"
    }

    fun build(invoice: Invoice, lines: List<InvoiceLine>, store: StoreDetails): String {
        val invoiceNo = invoiceNumber(invoice)
        val date = DateUtils.display(invoice.date)
        val gstin = invoice.sellerGstin
        val stateCode = gstin.take(2)
        val state = stateName(stateCode)
        val intra = true

        val gross = lines.sumOf { it.quantity * it.unitPrice }
        val lineDiscounts = lines.sumOf { it.discount }
        val totalDiscount = lineDiscounts + invoice.discount
        val taxable = (gross - totalDiscount).coerceAtLeast(0.0)
        val grand = invoice.totalAmount
        val roundOff = invoice.roundOff
        // Derive the GST split from the authoritative grand total (minus the
        // stored round-off) so CGST + SGST + Taxable + RoundOff reconcile exactly.
        val gstTotal = grand - taxable - roundOff
        val cgst = gstTotal / 2.0
        val sgst = cgst
        val lineCgstPct = invoice.taxPercent / 2.0

        val rows = lines.mapIndexed { idx, line ->
            val lineTaxable = line.quantity * line.unitPrice - line.discount
            val lineCgst = lineTaxable * invoice.taxPercent / 200.0
            val lineAmount = lineTaxable + lineCgst * 2
            """
            <tr>
              <td class="center">${idx + 1}</td>
              <td class="desc"><strong>${esc(line.product)}</strong></td>
              <td class="center">${line.quantity}</td>
              <td class="right">${num(line.unitPrice)}</td>
              <td class="right">${num(lineTaxable)}</td>
              <td class="right">${if (line.discount > 0) "− " + num(line.discount) else num(0.0)}</td>
              <td class="right">${fmtPct(lineCgstPct)}<br>${num(lineCgst)}</td>
              <td class="right">${fmtPct(lineCgstPct)}<br>${num(sgstFor(lineTaxable, invoice.taxPercent))}</td>
              <td class="right">${num(lineAmount)}</td>
            </tr>"""
        }.joinToString("\n")

        val totalQty = lines.sumOf { it.quantity }
        val received = invoice.receivedPaise / 100.0
        val balance = grand - received
        val payStatus = invoice.status

        return """
<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>${esc(store.name)} - Tax Invoice $invoiceNo</title>
<style>
  @page { size:A4; margin:8mm; }
  *{box-sizing:border-box}
  body{margin:0;background:#faf7f2;color:#111;font:10px Arial,Helvetica,sans-serif}
  .toolbar{width:210mm;margin:12px auto;text-align:right}
  .paper{width:210mm;min-height:297mm;margin:0 auto 20px;background:#fff;padding:8mm}
  .band{display:grid;grid-template-columns:1fr 1fr 1fr;background:#2c221e;color:#fff;font-weight:bold;text-transform:uppercase;font-size:11px;padding:7px 8px}
  .band span:nth-child(2){text-align:center}.band span:nth-child(3){text-align:right}
  .company-row,.party-row{display:grid;grid-template-columns:1fr 1fr;border:1px solid #888;border-top:0}
  .cell,.signature{overflow-wrap:anywhere;min-width:0}
  .cell{padding:5px 7px;min-height:52px;line-height:1.3}
  .cell+ .cell{border-left:1px solid #888}
  .company-name{font-size:13px;font-weight:bold;margin-bottom:4px}
  .meta{display:grid;grid-template-columns:1fr 1fr;gap:0}
  .meta div{padding:3px 6px;border-bottom:1px solid #aaa;min-height:21px}
  .meta div:nth-child(odd){border-right:1px solid #aaa}
  .meta strong{display:inline-block;min-width:78px}
  .party-title{background:#f2ece3;font-weight:bold;padding:5px 7px;border-bottom:1px solid #888}
  .party-row .cell{min-height:48px}
  table.items{width:100%;border-collapse:collapse;table-layout:fixed}
  .items th{background:#f2ece3;border:1px solid #777;padding:6px 4px;font-size:9px;text-align:center}
  .items td{border-left:1px solid #888;border-right:1px solid #888;padding:4px 4px;vertical-align:top;font-size:9px}
  .items tbody{height:55mm}
  .items tbody tr{height:18px}
  .items .desc{text-align:left}
  .items .right{text-align:right;white-space:nowrap}
  .items .center{text-align:center}
  .items tfoot td{border:1px solid #777;padding:6px 5px;font-weight:bold}
  .summary{display:grid;grid-template-columns:1fr 1fr;border:1px solid #777;border-top:0}
  .summary>div{padding:5px 7px;min-height:34px}
  .summary>div+div{border-left:1px solid #777}
  .summary table{width:100%;border-collapse:collapse}
  .summary td{padding:3px 2px}
  .summary td:last-child{text-align:right}
  .bottom{display:grid;grid-template-columns:1fr 1fr 1fr;border:1px solid #777;border-top:0;min-height:35mm}
  .bottom>div{padding:5px 7px;line-height:1.35}
  .bottom>div+div{border-left:1px solid #777}
  .bottom h4{margin:0 0 5px;font-size:10px;text-decoration:underline}
  .signature{text-align:right;display:flex;flex-direction:column;justify-content:space-between}
  .signature strong{margin-top:35px}
  .footnote{padding:6px 2px;text-align:center;font-size:9px}
  .unpaid{color:#9b2c2c}
  @media print{body{background:#fff}.toolbar{display:none}.paper{margin:0;width:auto;min-height:0;padding:0}}
  @media screen and (max-width:800px){.paper{width:100%;padding:10px}.band{font-size:9px}.items th,.items td{font-size:8px}}
</style>
</head>
<body>
<main class="paper">
  <div class="band"><span>Original for recipient</span><span>TAX INVOICE</span><span>Duplicate for transporter</span></div>

  <section class="company-row">
    <div class="cell">
      <div class="company-name">${esc(store.name)}</div>
      ${if (store.address.isBlank()) "" else esc(store.address).replace("\n", "<br>") + "<br>"}
      ${if (store.phone.isBlank()) "" else "Phone: ${esc(store.phone)}<br>"}
      ${if (store.email.isBlank()) "" else "Email: ${esc(store.email)}<br>"}
      GSTIN: ${esc(gstin.ifBlank { "Unregistered" })}
    </div>
    <div class="meta">
      <div><strong>Invoice No.</strong> $invoiceNo</div>
      <div><strong>Date</strong> $date</div>
      <div><strong>State</strong> ${esc(state)}</div>
      <div><strong>State Code</strong> ${esc(stateCode.ifBlank { "—" })}</div>
      <div><strong>Place of Supply</strong> ${esc(state)}</div>
      <div><strong>Supply Type</strong> ${if (intra) "Intra-State" else "Inter-State"}</div>
      <div><strong>Payment</strong> ${esc(invoice.paymentSummary())} ($payStatus)</div>
      <div><strong>Due Date</strong> —</div>
    </div>
  </section>

  <section class="party-row">
    <div>
      <div class="party-title">Billed To</div>
      <div class="cell"><strong>${esc(invoice.customerName)}</strong><br>
        ${if (invoice.customerPhone.isNotBlank()) "Mobile: +91 ${esc(invoice.customerPhone)}<br>" else ""}
        GSTIN: Unregistered
      </div>
    </div>
    <div>
      <div class="party-title">Shipped To</div>
      <div class="cell"><strong>${esc(invoice.customerName)}</strong><br>
        ${if (invoice.customerPhone.isNotBlank()) "Mobile: +91 ${esc(invoice.customerPhone)}<br>" else ""}
        State: ${esc(state)} (${esc(stateCode.ifBlank { "—" })})<br>
        Delivery: Store Pickup
      </div>
    </div>
  </section>

  <table class="items">
    <colgroup>
      <col style="width:5%"><col style="width:29%"><col style="width:8%"><col style="width:11%">
      <col style="width:12%"><col style="width:11%"><col style="width:10%"><col style="width:10%"><col style="width:14%">
    </colgroup>
    <thead><tr>
      <th>No.</th><th>Particulars / Description</th><th>Qty</th>
      <th>Rate (₹)</th><th>Taxable (₹)</th><th>Discount (₹)</th><th>CGST</th><th>SGST</th><th>Amount (₹)</th>
    </tr></thead>
    <tbody>
$rows
    </tbody>
    <tfoot><tr>
      <td colspan="3">Total</td>
      <td class="center">$totalQty</td>
      <td class="right">${num(gross)}</td>
      <td class="right">${if (totalDiscount > 0) "− " + num(totalDiscount) else num(0.0)}</td>
      <td class="right">${num(cgst)}</td>
      <td class="right">${num(sgst)}</td>
      <td class="right">${num(grand)}</td>
    </tr></tfoot>
  </table>

  <section class="summary">
    <div><strong>Amount in Words</strong><br>${esc(amountInWords(grand))}</div>
    <div><table>
      <tr><td>Gross Amount</td><td>₹${num(gross)}</td></tr>
      <tr><td>Discount</td><td>${if (totalDiscount > 0) "− ₹" + num(totalDiscount) else "₹0.00"}</td></tr>
      <tr><td>Taxable Value</td><td>₹${num(taxable)}</td></tr>
      <tr><td>CGST Total</td><td>₹${num(cgst)}</td></tr>
      <tr><td>SGST Total</td><td>₹${num(sgst)}</td></tr>
      ${if (kotlin.math.abs(roundOff) >= 0.005) "<tr><td>Round Off</td><td>${if (roundOff > 0) "+" else "−"} ₹${num(kotlin.math.abs(roundOff))}</td></tr>" else ""}
      <tr><td><strong>Grand Total</strong></td><td><strong>₹${num(grand)}</strong></td></tr>
    </table></div>
  </section>

  <section class="bottom">
    <div><h4>Terms &amp; Conditions</h4>
      1. Please retain this invoice for returns or exchanges.<br>
      2. Goods are subject to the store's return policy.<br>
      3. Verify items and invoice details at the time of purchase.
    </div>
    <div><h4>Payment / Bank Details</h4>
      Payment Mode: ${esc(invoice.paymentSummary())}<br>
      Invoice No: $invoiceNo<br>
      Amount Received: ₹${num(received)}<br>
      <span class="${if (invoice.paid) "" else "unpaid"}">Balance Due: ₹${num(balance)}</span>
    </div>
    <div class="signature">
      <div>For <strong>${esc(store.name)}</strong></div>
      <strong>Authorized Signatory</strong>
    </div>
  </section>
  <div class="footnote">Thank you for your business.</div>
</main>
</body>
</html>
""".trimIndent()
    }

    private fun gstOf(taxable: Double, taxPercent: Double): Double = taxable * taxPercent / 200.0

    private fun sgstFor(taxable: Double, taxPercent: Double): Double = gstOf(taxable, taxPercent)

    private fun fmtPct(v: Double): String =
        if (v == v.toLong().toDouble()) "${v.toLong()}%" else "${"%.1f".format(v)}%"

    /** Indian-grouped 2-decimal number without the ₹ symbol. */
    private fun num(v: Double): String = Money.format(v).removePrefix("₹")

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun stateName(code: String): String = when (code) {
        "01" -> "Jammu & Kashmir"; "02" -> "Himachal Pradesh"; "03" -> "Punjab"
        "04" -> "Chandigarh"; "05" -> "Uttarakhand"; "06" -> "Haryana"
        "07" -> "Delhi"; "08" -> "Rajasthan"; "09" -> "Uttar Pradesh"
        "10" -> "Bihar"; "11" -> "Sikkim"; "12" -> "Arunachal Pradesh"
        "13" -> "Nagaland"; "14" -> "Manipur"; "15" -> "Mizoram"
        "16" -> "Tripura"; "17" -> "Meghalaya"; "18" -> "Assam"
        "19" -> "West Bengal"; "20" -> "Jharkhand"; "21" -> "Odisha"
        "22" -> "Chhattisgarh"; "23" -> "Madhya Pradesh"; "24" -> "Gujarat"
        "26" -> "Dadra & Nagar Haveli and Daman & Diu"; "27" -> "Maharashtra"
        "29" -> "Karnataka"; "30" -> "Goa"; "31" -> "Lakshadweep"
        "32" -> "Kerala"; "33" -> "Tamil Nadu"; "34" -> "Puducherry"
        "35" -> "Andaman & Nicobar Islands"; "36" -> "Telangana"
        "37" -> "Andhra Pradesh"; "38" -> "Ladakh"; "97" -> "Other Territory"
        else -> "—"
    }

    // ---- amount in words (Indian numbering) ----

    private val ones = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )
    private val tens = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    fun amountInWords(amount: Double): String {
        var rupees = floor(amount).toLong()
        var paise = ((amount - rupees) * 100).roundToLong().toInt()
        // Rounding the paise fraction can push it to 100 — carry it into rupees.
        if (paise >= 100) {
            paise -= 100
            rupees += 1
        }
        val words = StringBuilder("Rupees ")
        if (rupees == 0L) words.append("Zero") else words.append(inWords(rupees))
        if (paise > 0) words.append(" and ").append(inWords(paise.toLong())).append(" Paise")
        words.append(" Only.")
        return words.toString()
    }

    private fun inWords(n: Long): String {
        if (n == 0L) return "Zero"
        val sb = StringBuilder()
        val crore = n / 10_000_000
        val lakh = (n % 10_000_000) / 100_000
        val thousand = (n % 100_000) / 1_000
        val rest = (n % 1_000).toInt()
        if (crore > 0) sb.append(inWords(crore)).append(" Crore ")
        if (lakh > 0) sb.append(twoOrThree(lakh.toInt())).append(" Lakh ")
        if (thousand > 0) sb.append(twoOrThree(thousand.toInt())).append(" Thousand ")
        if (rest > 0) sb.append(twoOrThree(rest))
        return sb.toString().trim().replace(Regex(" +"), " ")
    }

    private fun twoOrThree(n: Int): String = when {
        n >= 100 -> "${ones[n / 100]} Hundred" + (if (n % 100 > 0) " ${twoDigit(n % 100)}" else "")
        else -> twoDigit(n)
    }

    private fun twoDigit(n: Int): String = when {
        n < 20 -> ones[n]
        else -> tens[n / 10] + (if (n % 10 > 0) " ${ones[n % 10]}" else "")
    }
}
