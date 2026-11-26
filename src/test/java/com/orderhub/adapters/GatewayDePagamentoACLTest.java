package com.orderhub.adapters;

import com.orderhub.adapters.out.payment.GatewayDePagamentoACL;
import com.orderhub.adapters.out.payment.GatewayDePagamentoACL.ProvedorPagamentoExterno;
import com.orderhub.adapters.out.payment.GatewayDePagamentoACL.TransacaoExternaRequest;
import com.orderhub.adapters.out.payment.GatewayDePagamentoACL.TransacaoExternaResponse;
import com.orderhub.application.port.out.GatewayDePagamento.AutorizarPagamentoCommand;
import com.orderhub.domain.shared.Dinheiro;
import com.orderhub.domain.shared.Identificadores.PagamentoId;
import com.orderhub.domain.shared.Identificadores.PedidoId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@DisplayName("Adaptador Secundário GatewayDePagamentoACL (ARQ-44)")
class GatewayDePagamentoACLTest {

    private ProvedorPagamentoExterno provedor;
    private GatewayDePagamentoACL gateway;

    @BeforeEach
    void setUp() {
        provedor = mock(ProvedorPagamentoExterno.class);
        gateway = new GatewayDePagamentoACL(provedor);
    }

    @Test
    void deveAutorizarPagamentoComSucessoQuandoProvedorAprova() {
        when(provedor.autorizar(any(TransacaoExternaRequest.class)))
                .thenReturn(new TransacaoExternaResponse(
                        "tx-123",
                        "APPROVED",
                        null,
                        10000L,
                        Instant.now().toString()
                ));

        var cmd = new AutorizarPagamentoCommand(
                PagamentoId.criar("pag-1"),
                Dinheiro.criar(100.00),
                "CARTAO_CREDITO",
                "idem-key-1"
        );

        var result = gateway.autorizar(cmd);

        assertTrue(result.isOk());
        var res = result.getValue();
        assertTrue(res.aprovada());
        assertEquals("tx-123", res.pagamentoId().getValor());
        assertNull(res.motivoRecusa());
        verify(provedor, times(1)).autorizar(any(TransacaoExternaRequest.class));
    }

    @Test
    void deveRetornarRecusaQuandoProvedorNaoAprova() {
        when(provedor.autorizar(any(TransacaoExternaRequest.class)))
                .thenReturn(new TransacaoExternaResponse(
                        "tx-456",
                        "DECLINED",
                        "Saldo insuficiente",
                        5000L,
                        Instant.now().toString()
                ));

        var cmd = new AutorizarPagamentoCommand(
                PagamentoId.criar("pag-2"),
                Dinheiro.criar(50.00),
                "PIX",
                "idem-key-2"
        );

        var result = gateway.autorizar(cmd);

        assertTrue(result.isOk());
        var res = result.getValue();
        assertFalse(res.aprovada());
        assertEquals("Saldo insuficiente", res.motivoRecusa());
    }

    @Test
    void deveCapturarPagamentoComSucesso() {
        when(provedor.capturar(eq("pag-3"), eq(25000L)))
                .thenReturn(new TransacaoExternaResponse(
                        "pag-3",
                        "APPROVED",
                        null,
                        25000L,
                        Instant.now().toString()
                ));

        var result = gateway.capturar(
                PagamentoId.criar("pag-3"),
                Dinheiro.criar(250.00)
        );

        assertTrue(result.isOk());
        var res = result.getValue();
        assertTrue(res.capturado());
        assertEquals("pag-3", res.pagamentoId().getValor());
        assertEquals(BigDecimal.valueOf(250.00).setScale(2), res.valorCapturado().getValor());
    }

    @Test
    void deveEstornarPagamentoComSucesso() {
        when(provedor.estornar(eq("pag-4"), eq(15000L), eq("Cancelamento a pedido do cliente")))
                .thenReturn(new TransacaoExternaResponse(
                        "pag-4",
                        "APPROVED",
                        null,
                        15000L,
                        Instant.now().toString()
                ));

        var result = gateway.estornar(
                PagamentoId.criar("pag-4"),
                Dinheiro.criar(150.00),
                "Cancelamento a pedido do cliente"
        );

        assertTrue(result.isOk());
        var res = result.getValue();
        assertTrue(res.estornado());
    }

    @Test
    void deveRetornarErroQuandoProvedorLancarExcecao() {
        when(provedor.autorizar(any(TransacaoExternaRequest.class)))
                .thenThrow(new RuntimeException("Gateway de pagamento offline"));

        var cmd = new AutorizarPagamentoCommand(
                PagamentoId.criar("pag-5"),
                Dinheiro.criar(80.00),
                "BOLETO",
                "idem-key-5"
        );

        var result = gateway.autorizar(cmd);

        assertTrue(result.isErr());
        assertEquals("Gateway de pagamento offline", result.getError().getMessage());
    }
}
