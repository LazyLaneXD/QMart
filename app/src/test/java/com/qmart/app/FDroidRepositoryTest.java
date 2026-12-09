package com.qmart.app;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import org.junit.Test;

public class FDroidRepositoryTest {
    private FDroidRepository.Version version() {
        FDroidRepository.Version version = new FDroidRepository.Version();
        version.apkName = "org.example.app_1.apk";
        version.hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef";
        version.hashType = "sha256";
        return version;
    }

    @Test public void filtersAndroidVersionAndArchitecture() {
        FDroidRepository.Version version = version();
        version.minSdk = 24;
        version.maxSdk = 30;
        version.nativeCode = Arrays.asList("arm64-v8a");
        assertTrue(FDroidRepository.compatible(version, 28, new String[]{"arm64-v8a"}));
        assertFalse(FDroidRepository.compatible(version, 23, new String[]{"arm64-v8a"}));
        assertFalse(FDroidRepository.compatible(version, 31, new String[]{"arm64-v8a"}));
        assertFalse(FDroidRepository.compatible(version, 28, new String[]{"x86"}));
        version.nativeCode = Collections.emptyList();
        assertTrue(FDroidRepository.compatible(version, 28, new String[]{"x86"}));
    }

    @Test public void rejectsUnsafeNamesAndUnverifiableHashes() {
        FDroidRepository.Version version = version();
        version.apkName = "../other.apk";
        assertFalse(FDroidRepository.compatible(version, 28, new String[]{"x86"}));
        version.apkName = "other.apk";
        version.hashType = "sha1";
        assertFalse(FDroidRepository.compatible(version, 28, new String[]{"x86"}));
        version.hashType = "sha256";
        version.hash = "bad";
        assertFalse(FDroidRepository.compatible(version, 28, new String[]{"x86"}));
    }
}
