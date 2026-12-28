package br.com.leaosomogyi.lkd.concorrencia.domain;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.annotation.Version;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;
import org.springframework.data.mongodb.core.mapping.Field;
import org.springframework.data.mongodb.core.mapping.FieldType;

/**
 * Documento da coleção {@code products} (banco {@code lkd}), idêntico ao do repo .NET:
 * <pre>
 * { _id: ObjectId, name: string, sku: string, price: decimal128, stock: int32,
 *   createdAt: date (UTC), updatedAt: date (UTC), version: int64 }
 * </pre>
 * É o mesmo documento do post #7. As anotações fazem mais do que mapear: declaram os índices ({@code @Indexed}), a concorrência otimista
 * ({@code @Version}) e a auditoria ({@code @CreatedDate}, {@code @LastModifiedDate}). No .NET, os três viram código no
 * repository.
 * <p>
 * O {@code _class} que o Spring Data gravaria por padrão é desligado em
 * {@link br.com.leaosomogyi.lkd.concorrencia.config.MongoConfig}.
 */
@Document(collection = "products")
public class Product {

    /** String com 24 hex: o Spring Data converte para ObjectId no Mongo. */
    @Id
    private String id;

    private String name;

    /** Nome, chave e opções iguais aos do app .NET: os dois podem subir contra o mesmo banco. */
    @Indexed(name = "sku_unique", unique = true)
    private String sku;

    /** Sem o targetType, o Spring Data não saberia que este BigDecimal é um decimal128. */
    @Indexed(name = "price_asc")
    @Field(targetType = FieldType.DECIMAL128)
    private BigDecimal price;

    /** int primitivo -> int32 no BSON. */
    private int stock;

    /** Preenchido pela auditoria no insert. Instant -> BSON date (sempre UTC, precisão de milissegundos). */
    @CreatedDate
    private Instant createdAt;

    /** Preenchido pela auditoria em insert e {@code save}. O {@code findAndModify} NÃO passa por aqui. */
    @LastModifiedDate
    private Instant updatedAt;

    /**
     * Versão para a concorrência otimista. {@code Long} e não {@code long}, porque {@code null} tem significado: é uma
     * entidade nova, ou um documento gravado antes do post #7. Com o primitivo, "nova" seria a versão 0, e o Spring Data
     * começaria a contar em 1; o contrato (igual ao do .NET) começa em 0.
     */
    @Version
    private Long version;

    public Product() {
    }

    public Product(String name, String sku, BigDecimal price, int stock) {
        this.name = name;
        this.sku = sku;
        this.price = price;
        this.stock = stock;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getSku() {
        return sku;
    }

    public void setSku(String sku) {
        this.sku = sku;
    }

    public BigDecimal getPrice() {
        return price;
    }

    public void setPrice(BigDecimal price) {
        this.price = price;
    }

    public int getStock() {
        return stock;
    }

    public void setStock(int stock) {
        this.stock = stock;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(Instant createdAt) {
        this.createdAt = createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(Instant updatedAt) {
        this.updatedAt = updatedAt;
    }

    public Long getVersion() {
        return version;
    }

    public void setVersion(Long version) {
        this.version = version;
    }
}
