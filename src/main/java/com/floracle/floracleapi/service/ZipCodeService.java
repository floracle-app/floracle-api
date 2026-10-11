package com.floracle.floracleapi.service;

import com.floracle.floracleapi.exception.ResourceNotFound;
import com.floracle.floracleapi.model.ZipCode;
import com.floracle.floracleapi.repository.ZipCodeRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class ZipCodeService {

    private final ZipCodeRepository zipCodeRepository;

    @Autowired
    public ZipCodeService(ZipCodeRepository zipCodeRepository) {
        this.zipCodeRepository = zipCodeRepository;
    }

    public ZipCode getZipCodeData(String zipCodeString) {
        return zipCodeRepository.findById(zipCodeString)
                .orElseThrow(() -> new ResourceNotFound("Zip Code not found in database: " + zipCodeString));
    }
}
