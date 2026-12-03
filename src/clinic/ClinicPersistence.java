package clinic;

/** Owns a single database connection and the command transaction on it. */
public interface ClinicPersistence extends AutoCloseable {
    Db db();
    void begin();
    void commit();
    void rollback();
    @Override void close();
}
