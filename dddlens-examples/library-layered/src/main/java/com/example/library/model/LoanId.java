package com.example.library.model;

import jakarta.persistence.Embeddable;

/**
 * Identity of a loan: the member and the copy.
 */
@Embeddable
public class LoanId {

    private String member;

    private Long copy;

    /**
     * For the persistence provider.
     */
    protected LoanId() {
    }

    /**
     * Creates the identity.
     *
     * @param member number of the member
     * @param copy   number of the copy
     */
    public LoanId(final String member, final Long copy) {
        this.member = member;
        this.copy = copy;
    }

    /**
     * Number of the member.
     *
     * @return the member
     */
    public String member() {
        return member;
    }
}
