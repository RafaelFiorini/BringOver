package app.bringover.domain.analytics;

import app.bringover.domain.analytics.dto.AnalyticsDtos.LeadStatusReportRow;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.Font;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

@Service
public class LeadReportExportService {

    private static final ZoneId BUSINESS_ZONE = ZoneId.of("America/Sao_Paulo");
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private static final String[] HEADERS = {
            "ID", "Nome", "Telefone", "E-mail", "Status", "Origem", "Campanha",
            "Tipo de Imóvel", "Região", "Orçamento Mín", "Orçamento Máx",
            "Corretor", "Duplicidade", "Reatribuições",
            "Criado em", "Primeiro Contato", "Última Interação", "Tempo 1º Contato (min)"
    };

    public byte[] exportCsv(List<LeadStatusReportRow> rows) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            // UTF-8 BOM so Excel in Portuguese displays accents cleanly
            out.write(0xEF);
            out.write(0xBB);
            out.write(0xBF);

            CSVFormat format = CSVFormat.DEFAULT.builder()
                    .setDelimiter(';')
                    .setHeader(HEADERS)
                    .build();

            try (OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
                 CSVPrinter printer = new CSVPrinter(writer, format)) {
                for (LeadStatusReportRow row : rows) {
                    printer.printRecord(toValues(row));
                }
            }
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate CSV report.", ex);
        }
    }

    public byte[] exportXlsx(List<LeadStatusReportRow> rows) {
        try (XSSFWorkbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Relatorio Leads");

            CellStyle headerStyle = workbook.createCellStyle();
            Font boldFont = workbook.createFont();
            boldFont.setBold(true);
            headerStyle.setFont(boldFont);

            Row headerRow = sheet.createRow(0);
            for (int c = 0; c < HEADERS.length; c++) {
                Cell cell = headerRow.createCell(c);
                cell.setCellValue(HEADERS[c]);
                cell.setCellStyle(headerStyle);
            }

            int rowIdx = 1;
            for (LeadStatusReportRow item : rows) {
                Row r = sheet.createRow(rowIdx++);
                Object[] values = toValues(item);
                for (int c = 0; c < values.length; c++) {
                    Object val = values[c];
                    if (val instanceof Number num) {
                        r.createCell(c).setCellValue(num.doubleValue());
                    } else {
                        r.createCell(c).setCellValue(val != null ? val.toString() : "");
                    }
                }
            }

            for (int c = 0; c < HEADERS.length; c++) {
                sheet.setColumnWidth(c, 18 * 256);
            }

            workbook.write(out);
            return out.toByteArray();
        } catch (IOException ex) {
            throw new IllegalStateException("Failed to generate XLSX report.", ex);
        }
    }

    private Object[] toValues(LeadStatusReportRow r) {
        return new Object[]{
                r.id(),
                str(r.fullName()),
                str(r.phoneE164()),
                str(r.email()),
                r.status() != null ? r.status().name() : "",
                r.source() != null ? r.source().name() : "",
                str(r.campaignName()),
                str(r.propertyInterestType()),
                str(r.targetRegion()),
                r.budgetMin() != null ? r.budgetMin() : "",
                r.budgetMax() != null ? r.budgetMax() : "",
                str(r.assignedBrokerName()),
                r.duplicateStatus() != null ? r.duplicateStatus().name() : "",
                r.reassignmentCount(),
                fmtInstant(r.createdAt()),
                fmtInstant(r.firstContactAt()),
                fmtInstant(r.lastInteractionAt()),
                r.firstContactMinutes() != null ? r.firstContactMinutes() : ""
        };
    }

    private String fmtInstant(Instant instant) {
        if (instant == null) return "";
        return instant.atZone(BUSINESS_ZONE).format(DATE_TIME_FMT);
    }

    private String str(String value) {
        return value != null ? value : "";
    }
}
