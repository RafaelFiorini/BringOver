package app.bringover.domain.lead.ingestion;

import app.bringover.common.exception.BusinessRuleException;
import app.bringover.domain.lead.DuplicateStatus;
import app.bringover.domain.lead.Lead;
import app.bringover.domain.lead.LeadSource;
import app.bringover.domain.lead.ingestion.dto.ImportReport;
import app.bringover.domain.user.User;
import java.io.InputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilderFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

/**
 * Parses real-estate portal XML feeds (ZAP, VivaReal, OLX, and generic <leads><lead> structures)
 * with XXE protection and routes every record through the shared LeadIngestionService.
 */
@Service
public class XmlPortalImportService {

    private static final Set<String> ITEM_TAGS = Set.of(
            "lead", "contato", "cliente", "proposta", "interessado"
    );

    private final LeadIngestionService ingestionService;
    private final SpreadsheetParser moneyParser;

    public XmlPortalImportService(LeadIngestionService ingestionService, SpreadsheetParser moneyParser) {
        this.ingestionService = ingestionService;
        this.moneyParser = moneyParser;
    }

    public ImportReport importXml(MultipartFile file, String defaultCampaignName, User actor) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Arquivo XML não enviado ou vazio.");
        }

        Document doc = parseSafely(file);
        List<Element> items = findLeadElements(doc.getDocumentElement());
        if (items.isEmpty()) {
            throw new BusinessRuleException("Nenhum registro de lead encontrado no XML (esperado <lead>, <contato> ou <cliente>).");
        }

        List<Long> createdIds = new ArrayList<>();
        List<ImportReport.RowError> errors = new ArrayList<>();
        int flaggedDuplicates = 0;

        for (int idx = 0; idx < items.size(); idx++) {
            int itemNumber = idx + 1;
            try {
                Map<String, String> flat = flattenElement(items.get(idx));
                String fullName = firstPresent(flat, "nome", "name", "fullname", "full_name", "nomecompleto", "cliente");
                String phone = resolvePhone(flat);
                String email = firstPresent(flat, "email", "e-mail", "mail");
                String externalId = firstPresent(flat, "id", "externalid", "external_id", "codigo", "codigoimovel", "originleadid", "listingid");
                String campaign = firstPresent(flat, "campanha", "campaign", "origem", "portal", "leadorigin");
                if (campaign == null) {
                    campaign = defaultCampaignName;
                }
                String propertyType = firstPresent(flat, "tipo", "tipoimovel", "propertytype", "property_type", "interesse", "categoria");
                String region = firstPresent(flat, "bairro", "regiao", "cidade", "region", "neighborhood", "city");
                BigDecimal budgetMin = moneyParser.parseMoney(firstPresent(flat, "orcamentomin", "valormin", "budgetmin", "budget_min"));
                BigDecimal budgetMax = moneyParser.parseMoney(firstPresent(flat, "orcamentomax", "valormax", "orcamento", "valor", "preco", "price", "budget", "budgetmax"));

                Map<String, Object> rawPayload = new LinkedHashMap<>(flat);
                rawPayload.put("_fileName", file.getOriginalFilename());
                rawPayload.put("_itemNumber", itemNumber);

                Lead saved = ingestionService.ingestIsolated(
                        new LeadIngestionRecord(
                                fullName,
                                phone,
                                email,
                                LeadSource.XML_FEED,
                                externalId,
                                campaign,
                                propertyType,
                                region,
                                budgetMin,
                                budgetMax,
                                rawPayload
                        ),
                        actor
                );
                createdIds.add(saved.getId());
                if (saved.getDuplicateStatus() == DuplicateStatus.PENDING_REVIEW) {
                    flaggedDuplicates++;
                }
            } catch (Exception ex) {
                errors.add(new ImportReport.RowError(itemNumber, ex.getMessage()));
            }
        }

        return new ImportReport(
                file.getOriginalFilename(),
                LeadSource.XML_FEED,
                items.size(),
                createdIds.size(),
                0,
                0,
                flaggedDuplicates,
                errors.size(),
                createdIds,
                errors
        );
    }

    private Document parseSafely(MultipartFile file) {
        try (InputStream is = file.getInputStream()) {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
            factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
            factory.setFeature("http://xml.org/sax/features/external-general-entities", false);
            factory.setFeature("http://xml.org/sax/features/external-parameter-entities", false);
            factory.setXIncludeAware(false);
            factory.setExpandEntityReferences(false);
            return factory.newDocumentBuilder().parse(is);
        } catch (Exception ex) {
            throw new BusinessRuleException("XML inválido ou não permitido: " + ex.getMessage());
        }
    }

    private List<Element> findLeadElements(Element root) {
        List<Element> results = new ArrayList<>();
        if (root == null) return results;
        if (ITEM_TAGS.contains(root.getTagName().toLowerCase(Locale.ROOT))) {
            results.add(root);
            return results;
        }
        collectMatchingElements(root, results);
        return results;
    }

    private void collectMatchingElements(Element parent, List<Element> results) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node node = children.item(i);
            if (node instanceof Element el) {
                if (ITEM_TAGS.contains(el.getTagName().toLowerCase(Locale.ROOT))) {
                    results.add(el);
                } else {
                    collectMatchingElements(el, results);
                }
            }
        }
    }

    private Map<String, String> flattenElement(Element element) {
        Map<String, String> map = new LinkedHashMap<>();
        collectLeafText(element, map);
        return map;
    }

    private void collectLeafText(Element element, Map<String, String> target) {
        NodeList children = element.getChildNodes();
        boolean hasElementChild = false;
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child instanceof Element childEl) {
                hasElementChild = true;
                collectLeafText(childEl, target);
            }
        }
        if (!hasElementChild) {
            String key = element.getTagName().trim().toLowerCase(Locale.ROOT);
            String val = element.getTextContent() != null ? element.getTextContent().trim() : "";
            if (!val.isEmpty()) {
                target.putIfAbsent(key, val);
            }
        }
    }

    private String resolvePhone(Map<String, String> flat) {
        String ddd = firstPresent(flat, "ddd");
        String direct = firstPresent(flat, "telefone", "celular", "whatsapp", "phone", "phonenumber", "phone_number", "mobile", "fone", "numero");
        if (direct == null) return null;
        if (ddd != null && !direct.startsWith("+") && !direct.startsWith(ddd)) {
            return ddd + direct;
        }
        return direct;
    }

    private String firstPresent(Map<String, String> map, String... keys) {
        for (String key : keys) {
            String val = map.get(key);
            if (val != null && !val.isBlank()) {
                return val;
            }
        }
        return null;
    }
}
