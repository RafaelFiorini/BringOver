package app.bringover.domain.lead.ingestion;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.domain.lead.ingestion.dto.SpreadsheetColumnMapping;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

/**
 * Reads CSV (',' or ';'), legacy Excel (.xls), and modern Excel (.xlsx) into a uniform table
 * of headers + numbered rows, and suggests column mappings for Portuguese/English spreadsheets.
 */
@Component
public class SpreadsheetParser {

    public record ParsedRow(int rowNumber, Map<String, String> values) {
    }

    public record ParsedSheet(String fileType, List<String> headers, List<ParsedRow> rows) {
    }

    public ParsedSheet parse(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Arquivo não enviado ou vazio.");
        }
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename().toLowerCase(Locale.ROOT) : "";
        try (InputStream is = file.getInputStream()) {
            if (fileName.endsWith(".csv") || fileName.endsWith(".txt")) {
                return parseCsv(is);
            }
            if (fileName.endsWith(".xlsx")) {
                return parseExcel(is, "XLSX");
            }
            if (fileName.endsWith(".xls")) {
                return parseExcel(is, "XLS");
            }
            throw new BusinessRuleException("Formato não suportado. Envie um arquivo .csv, .xls ou .xlsx.");
        } catch (BusinessRuleException | IllegalArgumentException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BusinessRuleException("Não foi possível ler a planilha: " + ex.getMessage());
        }
    }

    public SpreadsheetColumnMapping suggestMapping(List<String> headers) {
        String fullName = findHeader(headers, "nome completo", "nome", "cliente", "lead", "contato", "full_name", "fullname", "name");
        String phone = findHeader(headers, "whatsapp", "celular", "telefone", "fone", "tel", "phone", "mobile", "phone_e164");
        String email = findHeader(headers, "e-mail", "email", "mail");
        String campaign = findHeader(headers, "campanha", "campaign", "origem", "anuncio", "utm_campaign");
        String property = findHeader(headers, "tipo imovel", "tipo de imovel", "imovel", "interesse", "produto", "property", "property_type");
        String region = findHeader(headers, "regiao", "bairro", "cidade", "localizacao", "region", "neighborhood", "city");
        String budgetMin = findHeader(headers, "orcamento min", "valor min", "budget_min", "min");
        String budgetMax = findHeader(headers, "orcamento max", "valor max", "orcamento", "valor", "preco", "budget_max", "budget", "price");
        String externalId = findHeader(headers, "id externo", "codigo", "external_id", "ref", "referencia");

        return new SpreadsheetColumnMapping(
                fullName, phone, email, campaign, property, region, budgetMin, budgetMax, externalId, null, Boolean.FALSE
        );
    }

    public BigDecimal parseMoney(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String cleaned = raw.replaceAll("[^0-9,.-]", "").trim();
        if (cleaned.isEmpty()) {
            return null;
        }
        // Brazilian format: "500.000,00" or "500000,50"
        if (cleaned.contains(",") && cleaned.contains(".")) {
            if (cleaned.lastIndexOf(',') > cleaned.lastIndexOf('.')) {
                cleaned = cleaned.replace(".", "").replace(",", ".");
            } else {
                cleaned = cleaned.replace(",", "");
            }
        } else if (cleaned.contains(",")) {
            cleaned = cleaned.replace(",", ".");
        } else if (cleaned.indexOf('.') != cleaned.lastIndexOf('.')) {
            // Multiple dots like "1.200.000" -> thousands separators
            cleaned = cleaned.replace(".", "");
        }
        try {
            BigDecimal val = new BigDecimal(cleaned);
            if (val.signum() < 0) {
                throw new IllegalArgumentException("Orçamento não pode ser negativo: " + raw);
            }
            return val;
        } catch (NumberFormatException ex) {
            throw new IllegalArgumentException("Valor monetário inválido: " + raw);
        }
    }

    private ParsedSheet parseCsv(InputStream is) throws IOException {
        List<String> lines = new ArrayList<>();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                lines.add(line);
            }
        }
        if (lines.isEmpty()) {
            throw new BusinessRuleException("A planilha CSV está vazia.");
        }

        // Strip UTF-8 BOM if present
        String firstLine = lines.get(0);
        if (firstLine.startsWith("\uFEFF")) {
            firstLine = firstLine.substring(1);
            lines.set(0, firstLine);
        }

        char delimiter = detectCsvDelimiter(firstLine);
        String content = String.join("\n", lines);

        CSVFormat format = CSVFormat.DEFAULT.builder()
                .setDelimiter(delimiter)
                .setTrim(true)
                .setIgnoreEmptyLines(true)
                .setHeader()
                .setSkipHeaderRecord(true)
                .build();

        try (CSVParser parser = CSVParser.parse(content, format)) {
            List<String> headers = parser.getHeaderNames().stream()
                    .map(String::trim)
                    .filter(h -> !h.isEmpty())
                    .toList();
            if (headers.isEmpty()) {
                throw new BusinessRuleException("Cabeçalho CSV não encontrado.");
            }

            List<ParsedRow> rows = new ArrayList<>();
            for (CSVRecord rec : parser) {
                Map<String, String> rowMap = new LinkedHashMap<>();
                boolean hasAnyValue = false;
                for (String header : headers) {
                    String val = rec.isMapped(header) ? rec.get(header) : "";
                    if (val != null) {
                        val = val.trim();
                    }
                    if (val != null && !val.isEmpty()) {
                        hasAnyValue = true;
                    }
                    rowMap.put(header, val != null ? val : "");
                }
                if (hasAnyValue) {
                    rows.add(new ParsedRow((int) rec.getRecordNumber() + 1, rowMap));
                }
            }
            return new ParsedSheet("CSV", headers, rows);
        }
    }

    private ParsedSheet parseExcel(InputStream is, String fileType) throws IOException {
        try (Workbook workbook = WorkbookFactory.create(is)) {
            if (workbook.getNumberOfSheets() == 0) {
                throw new BusinessRuleException("A planilha Excel não possui abas.");
            }
            Sheet sheet = workbook.getSheetAt(0);
            DataFormatter formatter = new DataFormatter(Locale.US);

            Row headerRow = null;
            int headerRowIdx = -1;
            for (int r = sheet.getFirstRowNum(); r <= sheet.getLastRowNum(); r++) {
                Row candidate = sheet.getRow(r);
                if (candidate != null && !isRowBlank(candidate, formatter)) {
                    headerRow = candidate;
                    headerRowIdx = r;
                    break;
                }
            }
            if (headerRow == null) {
                throw new BusinessRuleException("A planilha Excel está vazia.");
            }

            List<String> headers = new ArrayList<>();
            Map<Integer, String> colIndexToHeader = new LinkedHashMap<>();
            short lastCell = headerRow.getLastCellNum();
            for (int c = 0; c < lastCell; c++) {
                String label = formatCell(headerRow.getCell(c), formatter).trim();
                if (!label.isEmpty()) {
                    headers.add(label);
                    colIndexToHeader.put(c, label);
                }
            }
            if (headers.isEmpty()) {
                throw new BusinessRuleException("Cabeçalho não encontrado na primeira linha da planilha.");
            }

            List<ParsedRow> rows = new ArrayList<>();
            for (int r = headerRowIdx + 1; r <= sheet.getLastRowNum(); r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;

                Map<String, String> rowMap = new LinkedHashMap<>();
                boolean hasAnyValue = false;
                for (Map.Entry<Integer, String> entry : colIndexToHeader.entrySet()) {
                    String val = formatCell(row.getCell(entry.getKey()), formatter).trim();
                    if (!val.isEmpty()) {
                        hasAnyValue = true;
                    }
                    rowMap.put(entry.getValue(), val);
                }
                if (hasAnyValue) {
                    rows.add(new ParsedRow(r + 1, rowMap));
                }
            }
            return new ParsedSheet(fileType, headers, rows);
        }
    }

    private String formatCell(Cell cell, DataFormatter formatter) {
        if (cell == null) return "";
        if (cell.getCellType() == CellType.NUMERIC) {
            // Avoid scientific notation for integer phone numbers stored as Excel numeric cells
            double num = cell.getNumericCellValue();
            if (num == Math.floor(num) && !Double.isInfinite(num) && Math.abs(num) >= 1_000_000) {
                return Long.toString((long) num);
            }
        }
        return formatter.formatCellValue(cell);
    }

    private boolean isRowBlank(Row row, DataFormatter formatter) {
        for (int c = row.getFirstCellNum(); c < row.getLastCellNum(); c++) {
            if (c >= 0 && !formatCell(row.getCell(c), formatter).trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private char detectCsvDelimiter(String headerLine) {
        long semicolons = headerLine.chars().filter(ch -> ch == ';').count();
        long commas = headerLine.chars().filter(ch -> ch == ',').count();
        return semicolons > commas ? ';' : ',';
    }

    private String findHeader(List<String> headers, String... candidates) {
        for (String candidate : candidates) {
            String normCandidate = normalizeHeader(candidate);
            for (String header : headers) {
                if (normalizeHeader(header).equals(normCandidate)) {
                    return header;
                }
            }
        }
        for (String candidate : candidates) {
            String normCandidate = normalizeHeader(candidate);
            for (String header : headers) {
                if (normalizeHeader(header).contains(normCandidate)) {
                    return header;
                }
            }
        }
        return null;
    }

    private String normalizeHeader(String value) {
        String nfd = Normalizer.normalize(value.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        return nfd.replaceAll("\\p{InCombiningDiacriticalMarks}+", "").replaceAll("[\\s_-]+", " ");
    }
}
