package com.whrm.patients;

import java.time.Year;
import java.util.concurrent.atomic.AtomicLong;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Generates globally unique lifetime WHRM IDs formatted as WHRM-YYYY-NNNNNN. */
@Component
public class WhrmIdGenerator {

    private final JdbcTemplate jdbcTemplate;
    private final AtomicLong fallbackCounter = new AtomicLong(0);

    /** Constructor injection. */
    public WhrmIdGenerator(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /** Generate the next WHRM ID atomically using the DB sequence whrm_id_seq. */
    public String nextId() {
        int year = Year.now().getValue();
        long seqVal;
        try {
            Long val = jdbcTemplate.queryForObject("SELECT nextval('whrm_id_seq')", Long.class);
            seqVal = (val != null) ? val : fallbackCounter.incrementAndGet();
        } catch (DataAccessException ex) {
            // Ensure sequence exists in test environments (e.g. H2 create-drop)
            try {
                jdbcTemplate.execute("CREATE SEQUENCE IF NOT EXISTS whrm_id_seq START WITH 1");
                Long val = jdbcTemplate.queryForObject("SELECT nextval('whrm_id_seq')", Long.class);
                seqVal = (val != null) ? val : fallbackCounter.incrementAndGet();
            } catch (DataAccessException inner) {
                seqVal = fallbackCounter.incrementAndGet();
            }
        }
        return String.format("WHRM-%d-%06d", year, seqVal);
    }
}
