package pl.tlewand.shop.service;

import org.apache.commons.lang3.Validate;
import pl.tlewand.shop.model.product.Product;
import pl.tlewand.shop.repository.ProductRepository;

import java.math.BigDecimal;
import java.util.List;
import java.util.NoSuchElementException;

/// Business operations on products in the catalogue. Storage is delegated to [ProductRepository].
public class ProductService {
    private final ProductRepository productRepository;

    public ProductService(ProductRepository productRepository) {
        Validate.notNull(productRepository, "Product repository cannot be null");
        this.productRepository = productRepository;
    }

    /// Adds a new product to the catalogue.
    ///
    /// @throws IllegalArgumentException when a product with the same ID already exists
    public void add(Product product) {
        Validate.notNull(product, "Product cannot be null");
        Validate.isTrue(
                productRepository.find(product.getId()).isEmpty(),
                "Product with ID %d already exists", product.getId()
        );
        productRepository.save(product);
    }

    /// @throws NoSuchElementException when no product with given ID exists
    public Product find(long id) {
        return productRepository.find(id).orElseThrow(
                () -> new NoSuchElementException("No product with ID %d was found".formatted(id))
        );
    }

    /// Returns an unmodifiable copy of all products.
    public List<Product> findAll() {
        return List.copyOf(productRepository.findAll());
    }

    /// @throws NoSuchElementException when no product with given ID exists
    public void delete(long id) {
        find(id);
        productRepository.delete(id);
    }

    /// @throws NoSuchElementException when no product with given ID exists
    public void updateName(long id, String newName) {
        Product product = find(id);
        product.setName(newName);
        productRepository.update(product);
    }

    /// @throws NoSuchElementException when no product with given ID exists
    public void updatePrice(long id, BigDecimal newPrice) {
        Product product = find(id);
        product.setPrice(newPrice);
        productRepository.update(product);
    }

    /// @throws NoSuchElementException when no product with given ID exists
    public void updateStock(long id, int newStock) {
        Product product = find(id);
        product.setStock(newStock);
        productRepository.update(product);
    }
}

