package main.model;

import java.time.LocalDate;

// Một lượt đặt trước sách giấy đã hết bản. Ai đặt trước được giữ sách trước.
public class Reservation {
    private User user;
    private Book book;
    private LocalDate reservedDate;
    private LocalDate holdUntil; // null khi còn chờ; có ngày khi đã có bản giữ cho người này

    public Reservation(User user, Book book, LocalDate reservedDate, LocalDate holdUntil) {
        this.user = user;
        this.book = book;
        this.reservedDate = reservedDate;
        this.holdUntil = holdUntil;
    }

    public User getUser() {
        return user;
    }

    public Book getBook() {
        return book;
    }

    public LocalDate getReservedDate() {
        return reservedDate;
    }

    public LocalDate getHoldUntil() {
        return holdUntil;
    }

    public boolean isReady() {
        return holdUntil != null;
    }

    public void hold(LocalDate until) {
        this.holdUntil = until;
    }
}
