package com.example.library.web;

/**
 * A loan as the REST interface receives it.
 *
 * @param isbn   number of the book
 * @param copy   number of the copy
 * @param member number of the member
 */
public record LoanRequest(String isbn, Long copy, String member) {
}
