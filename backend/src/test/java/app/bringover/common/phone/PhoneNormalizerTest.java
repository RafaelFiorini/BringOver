package app.bringover.common.phone;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;

class PhoneNormalizerTest {

    private final PhoneNormalizer normalizer = new PhoneNormalizer("BR");

    @Test
    void normalizesBrazilianFormatsToE164() {
        assertThat(normalizer.toE164("(11) 98765-4321")).isEqualTo("+5511987654321");
        assertThat(normalizer.toE164("11987654321")).isEqualTo("+5511987654321");
        assertThat(normalizer.toE164("0055 11 98765-4321")).isEqualTo("+5511987654321");
        assertThat(normalizer.toE164("+55 21 99999-8888")).isEqualTo("+5521999998888");
    }

    @Test
    void rejectsBlankOrInvalidPhoneNumbers() {
        assertThatThrownBy(() -> normalizer.toE164("   "))
                .isInstanceOf(PhoneNormalizer.InvalidPhoneException.class);
        assertThatThrownBy(() -> normalizer.toE164("abc"))
                .isInstanceOf(PhoneNormalizer.InvalidPhoneException.class);
        assertThatThrownBy(() -> normalizer.toE164("123"))
                .isInstanceOf(PhoneNormalizer.InvalidPhoneException.class);
    }
}
