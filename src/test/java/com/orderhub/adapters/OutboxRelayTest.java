package com.orderhub.adapters;

import com.orderhub.adapters.out.messaging.OutboxRelay;
import com.orderhub.adapters.out.messaging.OutboxRelay.MessageBroker;
import com.orderhub.adapters.out.messaging.OutboxRelay.OutboxStorage;
import com.orderhub.domain.shared.Dinheiro;
import com.orderhub.domain.shared.EventosDeDominio.PagamentoConfirmado;
import com.orderhub.domain.shared.Identificadores.PagamentoId;
import com.orderhub.domain.shared.Identificadores.PedidoId;
import com.orderhub.domain.shared.Instante;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.*;

@DisplayName("Adaptador Secundário OutboxRelay (ARQ-50)")
class OutboxRelayTest {

    private OutboxStorage storage;
    private MessageBroker broker;
    private OutboxRelay relay;

    @BeforeEach
    void setUp() {
        storage = mock(OutboxStorage.class);
        broker = mock(MessageBroker.class);
        relay = new OutboxRelay(storage, broker);
    }

    @Test
    void deveProcessarLoteComSucessoEPublicarNoBroker() {
        var evento1 = new PagamentoConfirmado(PedidoId.criar("ped-1"), PagamentoId.criar("pag-1"), Dinheiro.criar(100.00), Instante.de(Instant.now()));
        var evento2 = new PagamentoConfirmado(PedidoId.criar("ped-2"), PagamentoId.criar("pag-2"), Dinheiro.criar(200.00), Instante.de(Instant.now()));

        when(storage.buscarEventosPendentes(10)).thenReturn(List.of(evento1, evento2));

        var result = relay.processarLote(10);

        assertTrue(result.isOk());
        assertEquals(2, result.getValue());

        verify(broker, times(1)).enviar("pedidos.PagamentoConfirmado", evento1);
        verify(broker, times(1)).enviar("pedidos.PagamentoConfirmado", evento2);
        verify(storage, times(1)).marcarComoPublicado(evento1);
        verify(storage, times(1)).marcarComoPublicado(evento2);
    }

    @Test
    void deveTratarLoteVazioSemErros() {
        when(storage.buscarEventosPendentes(5)).thenReturn(Collections.emptyList());

        var result = relay.processarLote(5);

        assertTrue(result.isOk());
        assertEquals(0, result.getValue());
        verifyNoInteractions(broker);
        verify(storage, never()).marcarComoPublicado(any());
    }

    @Test
    void deveRetornarErroQuandoBrokerFalhar() {
        var evento = new PagamentoConfirmado(PedidoId.criar("ped-3"), PagamentoId.criar("pag-3"), Dinheiro.criar(300.00), Instante.de(Instant.now()));
        when(storage.buscarEventosPendentes(1)).thenReturn(List.of(evento));
        doThrow(new RuntimeException("RabbitMQ connection dropped")).when(broker).enviar(anyString(), any());

        var result = relay.processarLote(1);

        assertTrue(result.isErr());
        assertEquals("RabbitMQ connection dropped", result.getError().getMessage());
        verify(storage, never()).marcarComoPublicado(evento);
    }
}
