package main.model;

// Chỉ những loại sách có số bản giới hạn mới cần theo dõi còn/hết.
// Ebook không implement interface này vì luôn có sẵn (Interface Segregation).
public interface Borrowable {
    boolean isAvailable();

    int getAvailableCopies();

    void takeCopy();   // cho mượn một bản

    void returnCopy(); // nhận lại một bản
}
