package db.migration;

import com.medirdv.profile.security.InsuranceNumberEncryption;
import java.sql.Connection;
import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

public class V4__unique_insurance_number extends BaseJavaMigration {
    @Override
    public void migrate(Context context) throws Exception {
        Connection connection = context.getConnection();
        try (var statement = connection.createStatement()) {
            statement.execute("ALTER TABLE patient_profiles ADD COLUMN insurance_number_fingerprint VARCHAR(44)");
        }
        var encryption = new InsuranceNumberEncryption(System.getenv("PROFILE_INSURANCE_ENCRYPTION_KEY"));
        try (var query = connection.prepareStatement("SELECT patient_id, insurance_number_encrypted FROM patient_profiles WHERE insurance_number_encrypted IS NOT NULL");
             var result = query.executeQuery();
             var update = connection.prepareStatement("UPDATE patient_profiles SET insurance_number_fingerprint = ? WHERE patient_id = ?")) {
            while (result.next()) {
                update.setString(1, encryption.fingerprint(encryption.decrypt(result.getString(2))));
                update.setObject(2, result.getObject(1));
                update.executeUpdate();
            }
        }
        try (var statement = connection.createStatement()) {
            statement.execute("ALTER TABLE patient_profiles ADD CONSTRAINT uq_patient_insurance_fingerprint UNIQUE (insurance_number_fingerprint)");
            statement.execute("ALTER TABLE patient_profiles ADD CONSTRAINT ck_patient_insurance_fingerprint CHECK ((insurance_number_encrypted IS NULL AND insurance_number_fingerprint IS NULL) OR (insurance_number_encrypted IS NOT NULL AND insurance_number_fingerprint IS NOT NULL))");
        }
    }
}
