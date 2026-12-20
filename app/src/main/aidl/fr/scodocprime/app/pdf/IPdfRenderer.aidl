package fr.scodocprime.app.pdf;

interface IPdfRenderer {
    int[] open(in ParcelFileDescriptor pdf);
    oneway void render(int page, int width, in ParcelFileDescriptor sink);
    void close();
}
