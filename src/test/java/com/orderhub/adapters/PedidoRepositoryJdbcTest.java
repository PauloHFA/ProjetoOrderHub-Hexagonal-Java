package com.orderhub.adapters;

import com.orderhub.adapters.out.persistence.PedidoRepositoryJdbc;
import com.orderhub.domain.pedido.ItemDoPedido;
import com.orderhub.domain.pedido.Pedido;
import com.orderhub.domain.shared.Dinheiro;
import com.orderhub.domain.shared.Email;
import com.orderhub.domain.shared.Identificadores.ClienteId;
import com.orderhub.domain.shared.Identificadores.PedidoId;
import com.orderhub.domain.shared.Identificadores.Sku;
import com.orderhub.domain.shared.Instante;
import com.orderhub.domain.shared.Quantidade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@DisplayName("Adaptador Secundário PedidoRepositoryJdbc (ARQ-40)")
class PedidoRepositoryJdbcTest {

    private JdbcTemplate jdbcTemplate;
    private PedidoRepositoryJdbc repository;

    @BeforeEach
    void setUp() {
        jdbcTemplate = mock(JdbcTemplate.class);
        repository = new PedidoRepositoryJdbc(jdbcTemplate);
    }

    @Test
    void deveRetornarVazioQuandoPedidoNaoEncontrado() {
        when(jdbcTemplate.query(anyString(), any(RowMapper.class), any(UUID.class)))
                .thenReturn(Collections.emptyList());

        var opt = repository.buscarPorId(PedidoId.criar("f47ac10b-58cc-4372-a567-0e02b2c3d479"));

        assertTrue(opt.isEmpty());
    }

    @Test
    void deveVerificarSePedidoExistePorId() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(UUID.class)))
                .thenReturn(1);

        boolean existe = repository.existePorId(PedidoId.criar("f47ac10b-58cc-4372-a567-0e02b2c3d479"));

        assertTrue(existe);
    }

    @Test
    void deveContarPedidosPorClienteId() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), any(UUID.class)))
                .thenReturn(5);

        int total = repository.contarPorClienteId(ClienteId.criar("f47ac10b-58cc-4372-a567-0e02b2c3d480"));

        assertEquals(5, total);
    }

    @Test
    void deveVerificarChaveDeIdempotencia() {
        when(jdbcTemplate.queryForObject(anyString(), eq(Integer.class), eq("chave-123"), any(Timestamp.class)))
                .thenReturn(1);

        boolean existe = repository.existeChaveIdempotencia("chave-123");

        assertTrue(existe);
    }

    @Test
    void deveRegistrarChaveDeIdempotencia() {
        repository.registrarChaveIdempotencia("chave-456", PedidoId.criar("f47ac10b-58cc-4372-a567-0e02b2c3d479"), 3600);

        verify(jdbcTemplate, times(1)).update(
                anyString(),
                eq("chave-456"),
                any(UUID.class),
                any(Timestamp.class),
                any(Timestamp.class)
        );
    }

    @Test
    void deveSalvarPedidoEItensComSucesso() {
        var pedido = Pedido.criar(
                PedidoId.criar("f47ac10b-58cc-4372-a567-0e02b2c3d479"),
                ClienteId.criar("f47ac10b-58cc-4372-a567-0e02b2c3d480"),
                Email.criar("teste@cliente.com"),
                List.of(
                        ItemDoPedido.criar(Sku.criar("SKU-1"), Quantidade.criar(2), Dinheiro.criar(50.00)),
                        ItemDoPedido.criar(Sku.criar("SKU-2"), Quantidade.criar(1), Dinheiro.criar(100.00))
                ),
                Instante.de(Instant.now())
        );

        repository.salvar(pedido);

        // 1 update para o pedido, 1 delete para itens anteriores, 2 inserts para os itens
        verify(jdbcTemplate, times(1)).update(
                contains("INSERT INTO pedidos"),
                any(UUID.class),
                any(UUID.class),
                eq("teste@cliente.com"),
                eq("CRIADO"),
                any(BigDecimal.class),
                eq("BRL"),
                eq(0),
                any(Timestamp.class),
                any(Timestamp.class)
        );

        verify(jdbcTemplate, times(1)).update(contains("DELETE FROM pedido_itens"), any(UUID.class));
        verify(jdbcTemplate, times(2)).update(contains("INSERT INTO pedido_itens"), any(), any(), any(), any(), any(), any());
    }
}
