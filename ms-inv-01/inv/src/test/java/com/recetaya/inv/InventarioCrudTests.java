package com.recetaya.inv;

import com.recetaya.inv.dto.ReservaItemDTO;
import com.recetaya.inv.dto.ReservaRequestDTO;
import com.recetaya.inv.model.EstadoReserva;
import com.recetaya.inv.service.InventarioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import tools.jackson.databind.ObjectMapper;

import javax.crypto.Mac;
import javax.crypto.SecretKey;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class InventarioCrudTests {

    @LocalServerPort
    private int puerto;

    @Autowired
    private SecretKey secretKey;

    @Autowired
    private InventarioService inventarioService;

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newHttpClient();

    private String token(String rol) throws Exception {
        // JWT exclusivamente para el entorno de pruebas H2 en memoria.
        long ahora = Instant.now().getEpochSecond();
        Base64.Encoder base64 = Base64.getUrlEncoder().withoutPadding();
        String cabecera = base64.encodeToString(
                "{\"alg\":\"HS256\",\"typ\":\"JWT\"}".getBytes(StandardCharsets.UTF_8));
        String claims = base64.encodeToString(json.writeValueAsBytes(Map.of(
                "iss", "recetaya-auth", "sub", "prueba@recetaya.cl", "id", 1,
                "rol", rol, "iat", ahora, "exp", ahora + 600)));
        String contenido = cabecera + "." + claims;
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(secretKey);
        return contenido + "." + base64.encodeToString(
                mac.doFinal(contenido.getBytes(StandardCharsets.UTF_8)));
    }

    private HttpResponse<String> solicitar(String metodo, String ruta, String token,
            Map<String, ?> datos) throws Exception {
        HttpRequest.Builder builder = HttpRequest.newBuilder(
                URI.create("http://localhost:" + puerto + "/api/inventario" + ruta));
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (datos == null) {
            builder.method(metodo, HttpRequest.BodyPublishers.noBody());
        } else {
            builder.header("Content-Type", "application/json");
            builder.method(metodo, HttpRequest.BodyPublishers.ofString(json.writeValueAsString(datos)));
        }
        return http.send(builder.build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpResponse<String> esperar(int estado, HttpResponse<String> respuesta) {
        assertEquals(estado, respuesta.statusCode(), respuesta.body());
        return respuesta;
    }

    private long id(HttpResponse<String> respuesta, String campo) {
        var nodo = json.readTree(respuesta.body()).get(campo);
        assertTrue(nodo != null && nodo.isIntegralNumber(), "ID ausente: " + campo);
        return nodo.asLong();
    }

    private Map<String, Object> medicamento(String nombre, double precio) {
        return Map.of("nombreComercial", nombre,
                "descripcionPresentacion", "Comprimidos 500 mg", "precioUnitario", precio);
    }

    private Map<String, String> sucursal(String nombre, String ubicacion) {
        return Map.of("nombreSucursal", nombre, "ubicacion", ubicacion);
    }

    @Test
    void crudMedicamentosYPermisos() throws Exception {
        String farmaceutico = token("FARMACEUTICO");
        String medico = token("MEDICO");
        long id = id(esperar(201, solicitar("POST", "/medicamentos", farmaceutico,
                medicamento("Medicamento EFT", 1000))), "idMedicamento");
        String ruta = "/medicamentos/" + id;

        esperar(401, solicitar("PUT", ruta, null, medicamento("Nuevo", 2000)));
        esperar(403, solicitar("PUT", ruta, medico, medicamento("Nuevo", 2000)));
        esperar(403, solicitar("DELETE", ruta, medico, null));
        esperar(400, solicitar("PUT", ruta, farmaceutico, medicamento(" ", 2000)));
        esperar(400, solicitar("PUT", ruta, farmaceutico, medicamento("Nuevo", -1)));
        esperar(200, solicitar("PUT", ruta, farmaceutico, medicamento("Medicamento EFT editado", 2000)));
        var consultado = esperar(200, solicitar("GET", ruta, medico, null));
        assertEquals("Medicamento EFT editado", json.readTree(consultado.body()).get("nombreComercial").asText());
        assertEquals(2000.0, json.readTree(consultado.body()).get("precioUnitario").asDouble());
        esperar(204, solicitar("DELETE", ruta, farmaceutico, null));
        esperar(404, solicitar("GET", ruta, farmaceutico, null));
        esperar(404, solicitar("PUT", ruta, farmaceutico, medicamento("Nuevo", 2000)));
        esperar(404, solicitar("DELETE", ruta, farmaceutico, null));
    }

    @Test
    void crudSucursalesYPermisos() throws Exception {
        String farmaceutico = token("FARMACEUTICO");
        String medico = token("MEDICO");
        String nombre = "Sucursal EFT " + UUID.randomUUID();
        long id = id(esperar(201, solicitar("POST", "/sucursales", farmaceutico,
                sucursal(nombre, "Santiago"))), "idSucursal");
        String ruta = "/sucursales/" + id;

        esperar(409, solicitar("POST", "/sucursales", farmaceutico, sucursal(nombre, "Santiago")));
        esperar(401, solicitar("DELETE", ruta, null, null));
        esperar(403, solicitar("PUT", ruta, medico, sucursal(nombre, "Providencia")));
        esperar(403, solicitar("DELETE", ruta, medico, null));
        esperar(400, solicitar("PUT", ruta, farmaceutico, sucursal(nombre, " ")));
        esperar(200, solicitar("PUT", ruta, farmaceutico, sucursal(nombre + " editada", "Providencia")));
        var consultada = esperar(200, solicitar("GET", ruta, medico, null));
        assertEquals(nombre + " editada", json.readTree(consultada.body()).get("nombreSucursal").asText());
        assertEquals("Providencia", json.readTree(consultada.body()).get("ubicacion").asText());
        esperar(204, solicitar("DELETE", ruta, farmaceutico, null));
        esperar(404, solicitar("GET", ruta, farmaceutico, null));
        esperar(404, solicitar("PUT", ruta, farmaceutico, sucursal(nombre, "Santiago")));
        esperar(404, solicitar("DELETE", ruta, farmaceutico, null));
    }

    @Test
    void protegeStockYReservasYConservaLaDispensacion() throws Exception {
        String farmaceutico = token("FARMACEUTICO");
        String nombre = "Sucursal protegida " + UUID.randomUUID();
        long sucursalId = inventarioService.crearSucursal(nombre, "Santiago").getIdSucursal();
        long medicamentoId = inventarioService.crearMedicamento("Medicamento protegido", "500 mg", 1000.0)
                .getIdMedicamento();
        inventarioService.agregarStockSucursal(medicamentoId, sucursalId, 10);
        String rutaSucursal = "/sucursales/" + sucursalId;
        String rutaMedicamento = "/medicamentos/" + medicamentoId;

        esperar(409, solicitar("DELETE", rutaMedicamento, farmaceutico, null));
        esperar(409, solicitar("DELETE", rutaSucursal, farmaceutico, null));
        esperar(200, solicitar("GET", rutaMedicamento, farmaceutico, null));
        esperar(200, solicitar("GET", rutaSucursal, farmaceutico, null));
        assertEquals(10, inventarioService.obtenerStock(medicamentoId, sucursalId).getCantidadDisponible());

        ReservaItemDTO item = new ReservaItemDTO();
        item.setIdMedicamento(medicamentoId);
        item.setCantidad(2);
        ReservaRequestDTO reserva = new ReservaRequestDTO();
        reserva.setIdReceta(90001L);
        reserva.setIdSucursal(sucursalId);
        reserva.setItems(List.of(item));
        var primera = inventarioService.verificarYReservarStock(reserva);
        var repetida = inventarioService.verificarYReservarStock(reserva);
        assertEquals(primera.getIdReservaReceta(), repetida.getIdReservaReceta());
        assertEquals(8, inventarioService.obtenerStock(medicamentoId, sucursalId).getCantidadDisponible());
        assertEquals(2, inventarioService.obtenerStock(medicamentoId, sucursalId).getCantidadReservada());

        esperar(409, solicitar("PUT", rutaSucursal, farmaceutico, sucursal(nombre + " renombrada", "Santiago")));
        esperar(200, solicitar("PUT", rutaSucursal, farmaceutico, sucursal(nombre, "Providencia")));
        esperar(409, solicitar("DELETE", rutaSucursal, farmaceutico, null));
        esperar(409, solicitar("DELETE", rutaMedicamento, farmaceutico, null));
        assertEquals(EstadoReserva.DISPENSADO, inventarioService.confirmarDispensacion(90001L).getEstadoReserva());
        assertEquals(8, inventarioService.obtenerStock(medicamentoId, sucursalId).getCantidadDisponible());
        assertEquals(0, inventarioService.obtenerStock(medicamentoId, sucursalId).getCantidadReservada());
    }
}
