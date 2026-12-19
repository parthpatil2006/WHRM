package com.whrm.records;

import java.io.IOException;
import java.io.InputStream;
import org.springframework.stereotype.Service;

/** Default no-op VirusScanService that marks all readable files CLEAN. */
@Service
public class NoopVirusScanService implements VirusScanService {

    @Override
    public ScanResult scan(InputStream data) {
        try {
            // Drain stream validation to verify readability
            byte[] buffer = new byte[4096];
            while (data.read(buffer) != -1) {
                // no-op scan
            }
            return ScanResult.CLEAN;
        } catch (IOException ex) {
            throw new ScanException("Unable to read stream during virus scan");
        }
    }
}
