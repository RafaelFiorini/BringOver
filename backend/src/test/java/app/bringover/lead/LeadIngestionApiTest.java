package app.bringover.lead;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.duplicate.LeadDuplicateMatchRepository;
import app.bringover.domain.lead.timeline.LeadInteractionRepository;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.domain.user.UserRepository;
import app.bringover.security.JwtService;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import org.apache.poi.hssf.usermodel.HSSFWorkbook;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Runs without outer @Transactional because batch imports use REQUIRES_NEW per row
 * so one bad row never rolls back valid rows.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LeadIngestionApiTest {

    private static final String API_KEY = "bringover-dev-webform-key";

    @Autowired private MockMvc mvc;
    @Autowired private LeadDuplicateMatchRepository duplicateMatchRepository;
    @Autowired private LeadInteractionRepository interactionRepository;
    @Autowired private LeadRepository leadRepository;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private User manager;
    private User broker;

    @BeforeEach
    void setup() {
        cleanup();
        manager = saveUser("gerente.ingest@bringover.app", Role.MANAGER);
        broker = saveUser("corretor.ingest@bringover.app", Role.BROKER);
    }

    @AfterEach
    void cleanup() {
        duplicateMatchRepository.deleteAll();
        interactionRepository.deleteAll();
        leadRepository.deleteAll();
        userRepository.deleteAll();
    }

    private User saveUser(String email, Role role) {
        User u = new User();
        u.setFullName(email.substring(0, email.indexOf('@')));
        u.setEmail(email);
        u.setPhoneE164("+5511999990000");
        u.setPasswordHash(passwordEncoder.encode("Senha@12345"));
        u.setRole(role);
        return userRepository.save(u);
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.generateAccessToken(user);
    }

    @Test
    void webFormRequiresApiKeyAndFlagsDuplicatesWithoutBlocking() throws Exception {
        String payload = """
                {"fullName":"Fernanda Lima","phone":"(11) 94444-5555","utmCampaign":"lancamento-jardins"}
                """;

        mvc.perform(post("/api/public/leads/web-form")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/public/leads/web-form")
                        .header("X-API-Key", "wrong-key")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isUnauthorized());

        mvc.perform(post("/api/public/leads/web-form")
                        .header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.received").value(true))
                .andExpect(jsonPath("$.status").value("RECEIVED"));

        // Spouse submits with same phone in different format -> still accepted, flagged internally
        mvc.perform(post("/api/public/leads/web-form")
                        .header("X-API-Key", API_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Ricardo Lima","phone":"11944445555"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("RECEIVED_FLAGGED"));

        assertThat(leadRepository.count()).isEqualTo(2);
    }

    @Test
    void csvPreviewDetectsSemicolonDelimiterAndSuggestsMapping() throws Exception {
        String csv = "\uFEFFNome Completo;Celular;Bairro;Orcamento\n"
                + "Julia Costa;(11) 91111-2222;Pinheiros;R$ 750.000,00\n"
                + "Marcos Costa;11911112222;Pinheiros;750000\n";

        MockMultipartFile file = new MockMultipartFile(
                "file", "leads.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)
        );

        mvc.perform(multipart("/api/leads/import/spreadsheet/preview")
                        .file(file)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fileType").value("CSV"))
                .andExpect(jsonPath("$.totalDataRows").value(2))
                .andExpect(jsonPath("$.headers", hasItem("Nome Completo")))
                .andExpect(jsonPath("$.suggestedMapping.fullNameColumn").value("Nome Completo"))
                .andExpect(jsonPath("$.suggestedMapping.phoneColumn").value("Celular"))
                .andExpect(jsonPath("$.suggestedMapping.targetRegionColumn").value("Bairro"))
                .andExpect(jsonPath("$.sampleRows", hasSize(2)));
    }

    @Test
    void xlsxImportSupportsCustomColumnMappingNumericPhonesCoupleDuplicatesAndRowIsolation() throws Exception {
        byte[] xlsxBytes = buildWorkbook(new XSSFWorkbook());
        MockMultipartFile file = new MockMultipartFile(
                "file",
                "clientes.xlsx",
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
                xlsxBytes
        );

        String mappingJson = """
                {
                  "fullNameColumn": "Pessoa",
                  "phoneColumn": "Fone Principal",
                  "targetRegionColumn": "Local",
                  "defaultCampaignName": "Feirao Dezembro"
                }
                """;

        mvc.perform(multipart("/api/leads/import/spreadsheet")
                        .file(file)
                        .param("mapping", mappingJson)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(3))
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.flaggedDuplicateCount").value(1))
                .andExpect(jsonPath("$.errorCount").value(1))
                .andExpect(jsonPath("$.errors[0].rowNumber").value(4));

        assertThat(leadRepository.count()).isEqualTo(2);
    }

    @Test
    void legacyXlsImportWorksAndBrokerIsForbidden() throws Exception {
        byte[] xlsBytes = buildWorkbook(new HSSFWorkbook());
        MockMultipartFile file = new MockMultipartFile("file", "antigo.xls", "application/vnd.ms-excel", xlsBytes);
        String mappingJson = """
                {"fullNameColumn":"Pessoa","phoneColumn":"Fone Principal"}
                """;

        mvc.perform(multipart("/api/leads/import/spreadsheet")
                        .file(file)
                        .param("mapping", mappingJson)
                        .header("Authorization", bearer(broker)))
                .andExpect(status().isForbidden());

        mvc.perform(multipart("/api/leads/import/spreadsheet")
                        .file(file)
                        .param("mapping", mappingJson)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.errorCount").value(1));
    }

    @Test
    void xmlPortalImportParsesContactsAndRejectsXxe() throws Exception {
        String xml = """
                <?xml version="1.0" encoding="UTF-8"?>
                <Contatos>
                    <Contato>
                        <Codigo>ZAP-1001</Codigo>
                        <Nome>Patricia Alves</Nome>
                        <DDD>21</DDD>
                        <Telefone>98888-7766</Telefone>
                        <Email>patricia@example.com</Email>
                        <Bairro>Barra da Tijuca</Bairro>
                        <TipoImovel>Apartamento</TipoImovel>
                        <Valor>R$ 920.000,00</Valor>
                    </Contato>
                    <Contato>
                        <Codigo>ZAP-1002</Codigo>
                        <Nome>Eduardo Alves</Nome>
                        <Telefone>(21) 98888-7766</Telefone>
                    </Contato>
                </Contatos>
                """;

        MockMultipartFile file = new MockMultipartFile(
                "file", "zap.xml", "application/xml", xml.getBytes(StandardCharsets.UTF_8)
        );

        mvc.perform(multipart("/api/leads/import/xml")
                        .file(file)
                        .param("defaultCampaignName", "ZAP Imoveis")
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.source").value("XML_FEED"))
                .andExpect(jsonPath("$.totalRows").value(2))
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.flaggedDuplicateCount").value(1))
                .andExpect(jsonPath("$.errorCount").value(0));

        // XXE attempt must be rejected
        String xxe = """
                <?xml version="1.0"?>
                <!DOCTYPE foo [ <!ENTITY xxe SYSTEM "file:///etc/passwd"> ]>
                <leads><lead><nome>&xxe;</nome><telefone>11999998888</telefone></lead></leads>
                """;
        MockMultipartFile xxeFile = new MockMultipartFile(
                "file", "bad.xml", "application/xml", xxe.getBytes(StandardCharsets.UTF_8)
        );

        mvc.perform(multipart("/api/leads/import/xml")
                        .file(xxeFile)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    void spreadsheetImportHandlesDecimalPhonesNullStringsAndMultiPhoneFallback() throws Exception {
        String csv = """
                NOME;CIDADE;FONE 1;FONE 5;FONE 6
                SANDRA CRISTINI;BRUSQUE;NULL;47992932102.0;NULL
                CESAR SENEN;JOINVILLE;4734657951.0;NULL;NULL
                SEM TELEFONE;FLORIANOPOLIS;NULL;NULL;NULL
                """;

        MockMultipartFile file = new MockMultipartFile(
                "file", "Lista MABREM.csv", "text/csv", csv.getBytes(StandardCharsets.UTF_8)
        );
        String mappingJson = """
                {"fullNameColumn":"NOME","phoneColumn":"FONE 5","targetRegionColumn":"CIDADE"}
                """;

        mvc.perform(multipart("/api/leads/import/spreadsheet")
                        .file(file)
                        .param("mapping", mappingJson)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalRows").value(3))
                .andExpect(jsonPath("$.createdCount").value(2))
                .andExpect(jsonPath("$.errorCount").value(1));

        assertThat(leadRepository.findAllByPhoneE164OrderByCreatedAtDesc("+5547992932102")).hasSize(1);
        assertThat(leadRepository.findAllByPhoneE164OrderByCreatedAtDesc("+554734657951")).hasSize(1);

        // Reprocess the same file with EMAIL column + 1 new row -> enriches existing, skips unchanged, creates only the new one
        String reprocessCsv = """
                NOME;CIDADE;FONE 1;FONE 5;EMAIL
                SANDRA CRISTINI;BRUSQUE;NULL;47992932102.0;sandra@email.com
                CESAR SENEN;JOINVILLE;4734657951.0;NULL;NULL
                NOVO LEAD;BLUMENAU;NULL;47999112233.0;novo@email.com
                """;
        MockMultipartFile reprocessFile = new MockMultipartFile(
                "file", "Lista MABREM.csv", "text/csv", reprocessCsv.getBytes(StandardCharsets.UTF_8)
        );
        String reprocessMapping = """
                {"fullNameColumn":"NOME","phoneColumn":"FONE 5","targetRegionColumn":"CIDADE","emailColumn":"EMAIL","reprocessMode":true}
                """;

        mvc.perform(multipart("/api/leads/import/spreadsheet")
                        .file(reprocessFile)
                        .param("mapping", reprocessMapping)
                        .header("Authorization", bearer(manager)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.createdCount").value(1))
                .andExpect(jsonPath("$.updatedCount").value(1))
                .andExpect(jsonPath("$.skippedCount").value(1))
                .andExpect(jsonPath("$.errorCount").value(0));

        var sandraLeads = leadRepository.findAllByPhoneE164OrderByCreatedAtDesc("+5547992932102");
        assertThat(sandraLeads).hasSize(1);
        assertThat(sandraLeads.get(0).getEmail()).isEqualTo("sandra@email.com");
    }

    private byte[] buildWorkbook(Workbook wb) throws Exception {
        try (wb; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = wb.createSheet("Leads");
            Row header = sheet.createRow(0);
            header.createCell(0).setCellValue("Pessoa");
            header.createCell(1).setCellValue("Fone Principal");
            header.createCell(2).setCellValue("Local");

            // Row 2: valid lead with numeric Excel phone cell
            Row r1 = sheet.createRow(1);
            r1.createCell(0).setCellValue("Beatriz Rocha");
            r1.createCell(1).setCellValue(11988776655L);
            r1.createCell(2).setCellValue("Moema");

            // Row 3: spouse with same phone as formatted string
            Row r2 = sheet.createRow(2);
            r2.createCell(0).setCellValue("Lucas Rocha");
            r2.createCell(1).setCellValue("(11) 98877-6655");
            r2.createCell(2).setCellValue("Moema");

            // Row 4: invalid phone -> should fail only this row
            Row r3 = sheet.createRow(3);
            r3.createCell(0).setCellValue("Lead Invalido");
            r3.createCell(1).setCellValue("123");
            r3.createCell(2).setCellValue("Centro");

            wb.write(out);
            return out.toByteArray();
        }
    }
}
