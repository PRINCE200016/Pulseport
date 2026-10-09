package com.pulseport.common;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class CodeGeneratorTest {

    @Autowired
    private CodeGenerator codeGenerator;

    @Test
    @DisplayName("Generates proper branch and member code formats")
    void generatesExpectedCodeFormats() {
        String branchCode1 = codeGenerator.nextBranchCode("GYM0007", 1);
        assertThat(branchCode1).isEqualTo("GYM0007-B01");

        String branchCode2 = codeGenerator.nextBranchCode("GYM0007", 12);
        assertThat(branchCode2).isEqualTo("GYM0007-B12");

        String memberCode = codeGenerator.nextMemberCode("GYM0007", 123);
        assertThat(memberCode).isEqualTo("GYM0007-M0123");
    }

    @Test
    @DisplayName("Generates gym code with GYM prefix")
    void generatesGymCode() {
        String gymCode = codeGenerator.nextGymCode();
        assertThat(gymCode).startsWith("GYM");
    }
}
