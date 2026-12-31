package main.model;

public class PrintedBook extends Book implements Borrowable {
    private int shelfNumber;
    private int totalCopies;
    private int borrowedCopies;

    public PrintedBook(String id, String title, String author, int shelfNumber) {
        this(id, title, author, shelfNumber, 1);
    }

    public PrintedBook(String id, String title, String author, int shelfNumber, int totalCopies) {
        super(id, title, author);
        if (totalCopies < 1) throw new IllegalArgumentException("Sách giấy phải có ít nhất 1 bản");
        this.shelfNumber = shelfNumber;
        this.totalCopies = totalCopies;
    }

    public int getShelfNumber() {
        return shelfNumber;
    }

    public int getTotalCopies() {
        return totalCopies;
    }

    @Override
    public int getAvailableCopies() {
        return totalCopies - borrowedCopies;
    }

    @Override
    public boolean isAvailable() {
        return getAvailableCopies() > 0;
    }

    @Override
    public void takeCopy() {
        if (!isAvailable()) throw new IllegalStateException("Đã hết bản để mượn: " + getId());
        borrowedCopies++;
    }

    @Override
    public void returnCopy() {
        if (borrowedCopies == 0) throw new IllegalStateException("Không có bản nào đang cho mượn: " + getId());
        borrowedCopies--;
    }

    @Override
    public int getBorrowDurationInDays() {
        return 14; // sách giấy mượn tối đa 14 ngày
    }

    @Override
    public String getInfo() {
        return super.getInfo() + String.format(" (%d/%d available) | Shelf: %d",
                getAvailableCopies(), totalCopies, shelfNumber);
    }
}
