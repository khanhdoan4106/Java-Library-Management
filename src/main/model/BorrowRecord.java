package main.model;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

public class BorrowRecord {
    private User user;
    private Book book;
    private LocalDate borrowDate;
    private LocalDate dueDate;
    private LocalDate returnDate; // null nếu chưa trả
    private int renewals;         // số lần đã gia hạn

    public BorrowRecord(User user, Book book, LocalDate borrowDate) {
        this(user, book, borrowDate, borrowDate.plusDays(book.getBorrowDurationInDays()), null, 0);
    }

    // Dùng khi nạp lại từ tệp
    public BorrowRecord(User user, Book book, LocalDate borrowDate, LocalDate dueDate, LocalDate returnDate,
                        int renewals) {
        this.user = user;
        this.book = book;
        this.borrowDate = borrowDate;
        this.dueDate = dueDate;
        this.returnDate = returnDate;
        this.renewals = renewals;
    }

    public User getUser() {
        return user;
    }

    public Book getBook() {
        return book;
    }

    public LocalDate getBorrowDate() {
        return borrowDate;
    }

    public LocalDate getDueDate() {
        return dueDate;
    }

    public LocalDate getReturnDate() {
        return returnDate;
    }

    public int getRenewals() {
        return renewals;
    }

    // Thêm một lượt mượn nữa, tính từ hạn trả hiện tại
    public void renew() {
        dueDate = dueDate.plusDays(book.getBorrowDurationInDays());
        renewals++;
    }

    public void markReturned(LocalDate returnDate) {
        this.returnDate = returnDate;
    }

    public boolean isOpen() {
        return returnDate == null;
    }

    // Số ngày trễ tính tới ngày trả, hoặc tới hôm nay nếu chưa trả
    public long getLateDays(LocalDate today) {
        LocalDate checkDate = (returnDate != null) ? returnDate : today;
        return Math.max(0, ChronoUnit.DAYS.between(dueDate, checkDate));
    }

    public boolean isOverdue(LocalDate today) {
        return getLateDays(today) > 0;
    }

    @Override
    public String toString() {
        String status = (returnDate == null) ? "Not returned" : "Returned on " + returnDate;
        return String.format("%s borrowed '%s' on %s (due %s) - %s",
                user.getName(), book.getTitle(), borrowDate, dueDate, status);
    }
}
