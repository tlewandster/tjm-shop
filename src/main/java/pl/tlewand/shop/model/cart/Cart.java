package pl.tlewand.shop.model.cart;

import org.apache.commons.lang3.Validate;
import pl.tlewand.shop.exception.OutOfStockException;
import pl.tlewand.shop.model.order.Client;
import pl.tlewand.shop.model.order.Order;
import pl.tlewand.shop.model.order.OrderItem;
import pl.tlewand.shop.model.product.Computer;
import pl.tlewand.shop.model.product.ComputerConfig;
import pl.tlewand.shop.model.product.Product;

import java.math.BigDecimal;
import java.util.*;

/// Holds order items before the order is placed and assigns them ID.
public class Cart {
    private final Map<Long, CartItem> items = new LinkedHashMap<>();
    private long itemIdCounter = 0;

    /// Validates product added to cart, checks product's availability in stock, and adds cart item by combining products with same ID and config.
    ///
    /// @throws OutOfStockException when requested quantity exceeds available stock (in that case, cart is not changed)
    public void addItem(Product product, ComputerConfig config, int qty) {
        validateProduct(product, config, qty);
        validateStock(product, qty);
        findSameItem(product, config)
                .ifPresentOrElse(cartItem -> cartItem.increaseQtyBy(qty)
                        , () -> addNewItem(product, config, qty)
                );
    }

    /// Removes item from shopping cart.
    ///
    /// @throws NoSuchElementException when no item with given itemId exists in cart
    public void removeItem(long itemId) {
        if (items.remove(itemId) == null) {
            throw new NoSuchElementException("Item " + itemId + " is not in cart");
        }
    }

    /// Removes all items from cart.
    public void clear() {
        items.clear();
    }

    /// Returns cart items.
    ///
    /// @return unmodifiable list of cart items
    public List<CartItem> getItems() {
        return List.copyOf(items.values());
    }

    /// Calculates total price of the cart by multiplying quantity of each item by its unit price without discounts.
    ///
    /// @return total price of all items, 0 for empty cart.
    public BigDecimal calculateTotalPrice() {
        return items.values().stream()
                .map(cartItem ->
                        cartItem.calculateUnitItemPrice()
                                .multiply(BigDecimal.valueOf(cartItem.getQty())))
                .reduce(BigDecimal::add)
                .orElse(BigDecimal.ZERO);
    }

    /// Creates [Order] for given [Client] from all cart items.
    /// **Items are copied to [OrderItem] along with the unit price at the time of checkout**,
    /// so any subsequent changes to the product price will not affect the order. Cart is not cleared.
    public Order checkout(Client client) {
        Validate.validState(!items.isEmpty(), "Cart cannot be empty at checkout");
        Validate.notNull(client, "client cannot be null");
        List<OrderItem> orderItems = items.values().stream()
                .map(cartItem -> new OrderItem(
                        cartItem.getProduct().getId(),
                        cartItem.getProduct().getName(),
                        cartItem.calculateUnitItemPrice(),
                        cartItem.getQty(),
                        cartItem.getItemConfig()
                ))
                .toList();
        return new Order(client, orderItems);
    }

    private static void validateProduct(Product product, ComputerConfig config, int qty) {
        Validate.notNull(product, "Product cannot be null");
        Validate.isTrue(qty > 0, "Quantity must be > 0");
        if (product instanceof Computer && config == null) {
            throw new IllegalArgumentException("Computer must have configuration");
        }
        if (!(product instanceof Computer) && config != null) {
            throw new IllegalArgumentException("Only computer can have configuration");
        }
    }

    private void validateStock(Product product, int qty) {
        int summaryQtySameItemsInCart = items.values().stream()
                .filter(cartItem -> cartItem.getProduct().getId() == product.getId())
                .mapToInt(CartItem::getQty).sum();
        int requestedQty = summaryQtySameItemsInCart + qty;
        int stock = product.getStock();
        if (requestedQty > stock) {
            throw new OutOfStockException("Requested quantity (%d pcs. %s) exceeds the current stock (%d)"
                    .formatted(requestedQty, product.getName(), stock));
        }
    }

    private Optional<CartItem> findSameItem(Product product, ComputerConfig config) {
        return items.values().stream()
                .filter((cartItem) ->
                        cartItem.getProduct().getId() == product.getId() &&
                                Objects.equals(cartItem.getItemConfig(), config))
                .findFirst();
    }

    private void addNewItem(Product product, ComputerConfig config, int qty) {
        itemIdCounter++;
        CartItem cartItem = new CartItem(itemIdCounter, product, config, qty);
        items.put(itemIdCounter, cartItem);
    }
}
