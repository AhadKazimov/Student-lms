package com.educationalproject.studentlms.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.IllegalTransactionStateException;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * An audit entry can only be written inside the transaction of the change it records, so the two are saved
 * together or not at all. Writing one on its own is refused (and nothing is written).
 */
@SpringBootTest
class AuditTransactionTest {

    @Autowired AuditService audit;

    @Test
    void anEntryOutsideATransactionIsRefused() {
        assertThatThrownBy(() -> audit.record(AuditService.event("GRADE_GIVEN", "submission", 1)))
                .isInstanceOf(IllegalTransactionStateException.class);
    }
}
