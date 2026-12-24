package app.bringover.common.phone;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import java.math.BigDecimal;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Converts free-form phone input ("(11) 98765-4321", "11987654321", "+55 11 9 8765 4321",
 * "47992932102.0" from Excel exports) into E.164 ("+5511987654321").
 * Numbers without country code assume the default region (BR).
 */
@Component
public class PhoneNormalizer {

    private static final Set<String> NULL_PLACEHOLDERS = Set.of("null", "n/a", "#n/a", "none", "nan", "-");

    private final PhoneNumberUtil util = PhoneNumberUtil.getInstance();
    private final String defaultRegion;

    public PhoneNormalizer(@Value("${app.leads.default-phone-region:BR}") String defaultRegion) {
        this.defaultRegion = defaultRegion;
    }

    public String toE164(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidPhoneException("Telefone é obrigatório.");
        }
        String cleaned = raw.trim();
        if (NULL_PLACEHOLDERS.contains(cleaned.toLowerCase())) {
            throw new InvalidPhoneException("Telefone ausente (" + raw + ").");
        }
        // Strip trailing decimal zeros from Excel/SQL exports (e.g. "47992932102.0" -> "47992932102")
        if (cleaned.matches("^\\+?\\d+\\.0+$")) {
            cleaned = cleaned.replaceFirst("\\.0+$", "");
        } else if (cleaned.matches("^\\d+(?:\\.\\d+)?[eE][+-]?\\d+$")) {
            // Handle Excel scientific notation (e.g. "4.7992932102E10")
            try {
                cleaned = new BigDecimal(cleaned).toBigInteger().toString();
            } catch (NumberFormatException ignored) {
                // fall through to libphonenumber
            }
        }
        // "0055..." international dialing prefix used in some spreadsheets
        if (cleaned.startsWith("00")) {
            cleaned = "+" + cleaned.substring(2);
        }
        try {
            PhoneNumber parsed = util.parse(cleaned, defaultRegion);
            if (!util.isPossibleNumber(parsed)) {
                throw new InvalidPhoneException("Telefone inválido: " + raw);
            }
            return util.format(parsed, PhoneNumberFormat.E164);
        } catch (NumberParseException e) {
            throw new InvalidPhoneException("Não foi possível interpretar o telefone: " + raw);
        }
    }

    public static class InvalidPhoneException extends IllegalArgumentException {
        public InvalidPhoneException(String message) {
            super(message);
        }
    }
}
