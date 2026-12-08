package app.bringover.common.phone;

import com.google.i18n.phonenumbers.NumberParseException;
import com.google.i18n.phonenumbers.PhoneNumberUtil;
import com.google.i18n.phonenumbers.PhoneNumberUtil.PhoneNumberFormat;
import com.google.i18n.phonenumbers.Phonenumber.PhoneNumber;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Converts free-form phone input ("(11) 98765-4321", "11987654321", "+55 11 9 8765 4321")
 * into E.164 ("+5511987654321"). Numbers without country code assume the default region (BR).
 */
@Component
public class PhoneNormalizer {

    private final PhoneNumberUtil util = PhoneNumberUtil.getInstance();
    private final String defaultRegion;

    public PhoneNormalizer(@Value("${app.leads.default-phone-region:BR}") String defaultRegion) {
        this.defaultRegion = defaultRegion;
    }

    public String toE164(String raw) {
        if (raw == null || raw.isBlank()) {
            throw new InvalidPhoneException("Phone is required.");
        }
        String cleaned = raw.trim();
        // "0055..." international dialing prefix used in some spreadsheets
        if (cleaned.startsWith("00")) {
            cleaned = "+" + cleaned.substring(2);
        }
        try {
            PhoneNumber parsed = util.parse(cleaned, defaultRegion);
            if (!util.isPossibleNumber(parsed)) {
                throw new InvalidPhoneException("Phone number is not valid: " + raw);
            }
            return util.format(parsed, PhoneNumberFormat.E164);
        } catch (NumberParseException e) {
            throw new InvalidPhoneException("Phone number could not be parsed: " + raw);
        }
    }

    public static class InvalidPhoneException extends IllegalArgumentException {
        public InvalidPhoneException(String message) {
            super(message);
        }
    }
}
