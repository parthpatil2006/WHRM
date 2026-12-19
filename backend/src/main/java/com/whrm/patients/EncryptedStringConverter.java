package com.whrm.patients;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

/** JPA AttributeConverter that transparently encrypts/decrypts String columns via EncryptionService. */
@Converter
public class EncryptedStringConverter implements AttributeConverter<String, String> {

    @Override
    public String convertToDatabaseColumn(String attribute) {
        if (attribute == null) {
            return null;
        }
        return EncryptionService.getInstance().encrypt(attribute);
    }

    @Override
    public String convertToEntityAttribute(String dbData) {
        if (dbData == null) {
            return null;
        }
        return EncryptionService.getInstance().decrypt(dbData);
    }
}
