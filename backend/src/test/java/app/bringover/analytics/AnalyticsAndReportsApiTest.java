package app.bringover.analytics;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadRepository;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.LeadStatus;
import app.bringover.domain.lead.timeline.InteractionType;
import app.bringover.domain.lead.timeline.TimelineService;
import app.bringover.domain.user.Role;
import app.bringover.domain.user.User;
import app.bringover.support.ApiTestSupport;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class AnalyticsAndReportsApiTest extends ApiTestSupport {

    @Autowired private LeadRepository leadRepository;
    @Autowired private TimelineService timelineService;

    private User admin;
    private User broker1;
    private User broker2;

    @BeforeEach
    void setupData() {
        admin = newUser("admin.rep@bringover.app", Role.ADMIN, null);
        broker1 = newUser("corretor1.rep@bringover.app", Role.BROKER, null);
        broker2 = newUser("corretor2.rep@bringover.app", Role.BROKER, null);

        Instant now = Instant.now();

        Lead l1 = new Lead();
        l1.setFullName("Cliente Fechado");
        l1.setPhoneE164("+5511988880001");
        l1.setSource(LeadSource.META_ADS);
        l1.setStatus(LeadStatus.WON);
        l1.setAssignedBroker(broker1);
        l1.setAssignedAt(now.minus(40, ChronoUnit.MINUTES));
        l1.setFirstContactAt(now.minus(20, ChronoUnit.MINUTES)); // 20 min first contact
        leadRepository.save(l1);

        Lead l2 = new Lead();
        l2.setFullName("Cliente Novo");
        l2.setPhoneE164("+5511988880002");
        l2.setSource(LeadSource.WEB_FORM);
        l2.setStatus(LeadStatus.NEW);
        l2.setAssignedBroker(broker2);
        l2.setAssignedAt(now.minus(70, ChronoUnit.MINUTES));
        l2 = leadRepository.save(l2);

        timelineService.record(l2, null, InteractionType.SLA_BREACH, "SLA estourado", Map.of("brokerId", broker2.getId()));
    }

    @Test
    void overviewAndBrokerLeaderboardRespectRbacScope() throws Exception {
        // Admin sees both leads (50% conversion, 20 min avg first contact)
        mvc.perform(get("/api/analytics/overview").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLeads").value(2))
                .andExpect(jsonPath("$.wonLeads").value(1))
                .andExpect(jsonPath("$.conversionRatePercent").value(50.0))
                .andExpect(jsonPath("$.averageFirstContactMinutes").value(20.0))
                .andExpect(jsonPath("$.byStatus.WON").value(1))
                .andExpect(jsonPath("$.byStatus.NEW").value(1));

        // Broker 1 sees only own lead (100% conversion)
        mvc.perform(get("/api/analytics/overview").header("Authorization", bearer(broker1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalLeads").value(1))
                .andExpect(jsonPath("$.wonLeads").value(1))
                .andExpect(jsonPath("$.conversionRatePercent").value(100.0));

        // Broker leaderboard shows broker1 first (1 won, 0 breaches) and broker2 second (0 won, 1 breach)
        mvc.perform(get("/api/analytics/brokers").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].brokerId").value(broker1.getId()))
                .andExpect(jsonPath("$[0].wonCount").value(1))
                .andExpect(jsonPath("$[0].slaBreachCount").value(0))
                .andExpect(jsonPath("$[1].brokerId").value(broker2.getId()))
                .andExpect(jsonPath("$[1].slaBreachCount").value(1));
    }

    @Test
    void leadStatusReportWorksInJsonCsvAndXlsxFormats() throws Exception {
        // JSON filtered by status=WON
        mvc.perform(get("/api/reports/leads?status=WON").header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(1)))
                .andExpect(jsonPath("$[0].fullName").value("Cliente Fechado"))
                .andExpect(jsonPath("$[0].status").value("WON"));

        // CSV export
        byte[] csvBytes = mvc.perform(get("/api/reports/leads/export?format=csv")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("relatorio-leads-status.csv")))
                .andReturn().getResponse().getContentAsByteArray();

        String csvText = new String(csvBytes, StandardCharsets.UTF_8);
        assertThat(csvText).contains("Nome;Telefone");
        assertThat(csvText).contains("Cliente Fechado;+5511988880001");
        assertThat(csvText).contains("WON");

        // XLSX export (parseable by Apache POI)
        byte[] xlsxBytes = mvc.perform(get("/api/reports/leads/export?format=xlsx&status=NEW")
                        .header("Authorization", bearer(admin)))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("relatorio-leads-status.xlsx")))
                .andReturn().getResponse().getContentAsByteArray();

        try (var wb = WorkbookFactory.create(new ByteArrayInputStream(xlsxBytes))) {
            var sheet = wb.getSheetAt(0);
            assertThat(sheet.getRow(0).getCell(1).getStringCellValue()).isEqualTo("Nome");
            assertThat(sheet.getRow(1).getCell(1).getStringCellValue()).isEqualTo("Cliente Novo");
            assertThat(sheet.getRow(1).getCell(4).getStringCellValue()).isEqualTo("NEW");
        }
    }
}
