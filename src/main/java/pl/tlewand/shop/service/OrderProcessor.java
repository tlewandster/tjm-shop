package pl.tlewand.shop.service;

import org.apache.commons.lang3.Validate;
import pl.tlewand.shop.exception.OutOfStockException;
import pl.tlewand.shop.model.order.Invoice;
import pl.tlewand.shop.model.order.Order;
import pl.tlewand.shop.model.order.OrderItem;
import pl.tlewand.shop.model.product.Product;
import pl.tlewand.shop.repository.InvoiceRepository;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.util.stream.Collectors;
import java.util.stream.Stream;

public class OrderProcessor {
    private static final int PROCESSING_TIME_IN_MILLIS = 200;
    private static final int THREAD_POOL_SIZE = 10;

    /// Result of processing single order in batch.
    ///
    /// @param order order to which result applies.
    /// @param invoice invoice generated for given order, `null` when processing failed
    /// @param exception exception that occurred while processing the order, `null` if order was processed successfully
    public record OrderResult(Order order, Invoice invoice, RuntimeException exception) {}
    private final ProductService productService;
    private final InvoiceRepository invoiceRepository;
    private final AtomicLong invoiceNumber = new AtomicLong(0);

    public OrderProcessor(ProductService productService, InvoiceRepository invoiceRepository) {
        Validate.notNull(productService, "productService can not be null");
        Validate.notNull(invoiceRepository, "invoiceRepository can not be null");
        this.productService = productService;
        this.invoiceRepository = invoiceRepository;
    }

    private static List<OrderResult> collectResults(List<Future<OrderResult>> futureResults) throws InterruptedException, ExecutionException {
        List<OrderResult> orderResults = new ArrayList<>();
        for (Future<OrderResult> futureResult : futureResults) {
            orderResults.add(futureResult.get());
        }

        return List.copyOf(orderResults);
    }

    /// Processes order, verifies it, and reduces the inventory level, generates an invoice and saves it to repository.
    /// Between updating the inventory status and creating the invoice, it simulates a long-running order processing operation.
    ///
    /// @param order [Order] to be processed
    ///
    /// @return [Invoice] generated based on valid order.
    ///
    /// @throws OutOfStockException when requested quantity exceeds available stock (in that case, stock is not changed)
    /// @throws NoSuchElementException when no product from order items was found (in that case, stock is not changed too)
    public Invoice process(Order order) {
        validateAndReduceStock(order);
        simulateLongOrderProcessing();
        Invoice invoice = generateInvoice(order);
        invoiceRepository.save(invoice);
        return invoice;
    }

    /// Processes list of orders synchronously. There is one result for each order, in order specified in input list.
    /// Failed order does not interrupt others, and reason for failure is recorded in [OrderResult].
    ///
    /// @param orders [Order] collection for processing
    ///
    /// @return unmodifiable list of [OrderResult]. Results are in the same order as the input requests.
    public List<OrderResult> processOrdersSync(List<Order> orders) {
        List<OrderResult> results = new ArrayList<>();
        for (Order order : orders){
            results.add(processToResult(order));
        }
        return List.copyOf(results);
    }

    private OrderResult processToResult(Order order) {
        try {
            return new OrderResult(order, process(order), null);
        } catch (RuntimeException e) {
            return new OrderResult(order, null, e);
        }
    }

    /// Processes list of orders asynchronously. Orders are processed in parallel in pool of [THREAD_POOL_SIZE] threads.
    ///  Failed order does not interrupt others, and reason for failure is recorded in [OrderResult].
    ///
    /// @param orders [Order] collection for processing
    ///
    /// @return unmodifiable list of [OrderResult]. Results are in the same order as the input requests.
    public List<OrderResult> processOrdersAsync(List<Order> orders) throws InterruptedException, ExecutionException {
        List<Callable<OrderResult>> tasks = createOrderProcessingTasks(orders);
        try (ExecutorService pool = Executors.newFixedThreadPool(THREAD_POOL_SIZE)) {
            List<Future<OrderResult>> futureResults = pool.invokeAll(tasks);
            return collectResults(futureResults);
        }
    }

    /// Checks availability of each item in order in inventory, and if there is sufficient quantity,
    /// reduces inventory count by number of items in order. Method is thread-safe.
    /// Checking and removing the inventory status occur simultaneously,
    /// so two threads cannot both pass validation and sell the same item at the same time.
    ///
    /// @param order [Order] to be validated
    ///
    /// @throws OutOfStockException when requested quantity exceeds available stock (in that case, stock is not changed)
    /// @throws NoSuchElementException when no product from order items was found (in that case, stock is not changed too)
    private synchronized void validateAndReduceStock(Order order) {
        validateStock(order);
        reduceStocks(order);
    }

    private Invoice generateInvoice(Order order) {
        return new Invoice(invoiceNumber.incrementAndGet(), order);
    }

    private void validateStock(Order order) {
        getStreamIdQtyFrom(order).forEach(entry -> {
            Product product = productService.find(entry.getKey());
            int stock = product.getStock();
            Integer requestedQty = entry.getValue();
            if (requestedQty > stock) {
                throw new OutOfStockException("Requested quantity (%d pcs. %s) exceeds the current stock (%d)".formatted(requestedQty, product.getName(), stock));
            }
        });
    }

    private void reduceStocks(Order order) {
        getStreamIdQtyFrom(order).forEach(entry -> {
            Long productId = entry.getKey();
            Integer qty = entry.getValue();
            int newStock = productService.find(productId).getStock() - qty;
            productService.updateStock(productId, newStock);
        });
    }

    private Stream<Map.Entry<Long, Integer>> getStreamIdQtyFrom(Order order) {
        return order.getOrderItems().stream()
                .collect(Collectors.groupingBy(OrderItem::productId, Collectors.summingInt(OrderItem::qty)))
                .entrySet().stream();
    }

    private void simulateLongOrderProcessing() {
        try {
            Thread.sleep((long) OrderProcessor.PROCESSING_TIME_IN_MILLIS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /// Wraps each order in [Callable] that processes it and returns its [OrderResult].
    ///
    /// Command pattern: each task is a command object, and is passed to [ExecutorService].
    private List<Callable<OrderResult>> createOrderProcessingTasks(List<Order> orders) {
        List<Callable<OrderResult>> tasks = new ArrayList<>();
        for (Order order : orders) {
            tasks.add(() -> processToResult(order));
        }
        return tasks;
    }
}