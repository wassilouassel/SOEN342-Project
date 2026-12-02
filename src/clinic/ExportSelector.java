package clinic;

import java.util.Locale;

public record ExportSelector(ExportKind kind, String value) {
    static ExportKind parseKind(String input) {
        try {
            return ExportKind.valueOf(input.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new ClinicException("invalidInput", "Choose PROFESSIONAL, PATIENT, or REFERRAL_TYPE");
        }
    }
}
