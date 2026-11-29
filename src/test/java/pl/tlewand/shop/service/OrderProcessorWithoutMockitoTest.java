package pl.tlewand.shop.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import pl.tlewand.shop.model.order.Client;
import pl.tlewand.shop.model.order.Order;
import pl.tlewand.shop.model.order.OrderItem;
import pl.tlewand.shop.model.product.Electronics;
import pl.tlewand.shop.model.product.Product;
import pl.tlewand.shop.repository.InMemoryInvoiceRepository;
import pl.tlewand.shop.repository.InMemoryProductRepository;
import pl.tlewand.shop.repository.InvoiceRepository;
import pl.tlewand.shop.repository.ProductRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

public class OrderProcessorWithoutMockitoTest {

    private OrderProcessor orderProcessor;
    private Client client;
    private OrderItem orderItem;
    private ProductService productService;
    private InvoiceRepository invoiceRepository;

    @BeforeEach
    void setUp() {
        ProductRepository productRepository = new InMemoryProductRepository();
        this.productService = new ProductService(productRepository);
        this.invoiceRepository = new InMemoryInvoiceRepository();
        this.orderProcessor = new OrderProcessor(productService, invoiceRepository);

        this.client = new Client(1, "Jaś Kunefał", "Mars");
        Product product = new Electronics(1, "Electronics", BigDecimal.valueOf(100), 100);
        productService.add(product);

        this.orderItem = new OrderItem(1, "Electronics", new BigDecimal("100"), 2, null);
    }

    private List<Order> createOrders(int count) {
        return IntStream.rangeClosed(1, count)
                .mapToObj(i -> new Order(client, List.of(orderItem)))
                .toList();
    }

    @Test
    void shouldProcessSeriesOfOrdersSync(){
        List<Order> orders = createOrders(100);

        List<OrderProcessor.OrderResult> results = orderProcessor.processOrdersSync(orders);

        assertThat(results).filteredOn(result->result.invoice()!=null).hasSize(50);
        assertThat(productService.find(1).getStock()).isEqualTo(0);
        assertThat(invoiceRepository.findAll()).hasSize(50);
    }

    @Test
    void shouldProcessSeriesOfOrdersAsync() throws ExecutionException, InterruptedException {
        List<Order> orders = createOrders(100);

        List<OrderProcessor.OrderResult> results = orderProcessor.processOrdersAsync(orders);

        assertThat(results).filteredOn(result->result.invoice()!=null).hasSize(50);
        assertThat(productService.find(1).getStock()).isEqualTo(0);
        assertThat(invoiceRepository.findAll()).hasSize(50);
    }
}
