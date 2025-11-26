import server.SimpleHttpServer;

void main() {
    SimpleHttpServer server = new SimpleHttpServer(8080, new File("www"));
    server.start();
}
