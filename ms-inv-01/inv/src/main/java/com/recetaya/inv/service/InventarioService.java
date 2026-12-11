package com.recetaya.inv.service;

import com.recetaya.inv.dto.ReservaItemDTO;
import com.recetaya.inv.dto.ReservaRequestDTO;
import com.recetaya.inv.model.DetalleReservaReceta;
import com.recetaya.inv.model.EstadoReserva;
import com.recetaya.inv.model.Medicamento;
import com.recetaya.inv.model.ReservaReceta;
import com.recetaya.inv.model.StockSucursal;
import com.recetaya.inv.model.Sucursal;
import com.recetaya.inv.repository.DetalleReservaRecetaRepository;
import com.recetaya.inv.repository.MedicamentoRepository;
import com.recetaya.inv.repository.ReservaRecetaRepository;
import com.recetaya.inv.repository.StockSucursalRepository;
import com.recetaya.inv.repository.SucursalRepository;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

@Service
public class InventarioService {

    private final ReservaRecetaRepository reservaRecetaRepository;
    private final DetalleReservaRecetaRepository detalleReservaRecetaRepository;
    private final StockSucursalRepository stockSucursalRepository;
    private final MedicamentoRepository medicamentoRepository;
    private final SucursalRepository sucursalRepository;

    @Autowired
    public InventarioService(
        ReservaRecetaRepository reservaRecetaRepository,
        DetalleReservaRecetaRepository detalleReservaRecetaRepository,
        StockSucursalRepository stockSucursalRepository,
        MedicamentoRepository medicamentoRepository,
        SucursalRepository sucursalRepository
    ) {
        this.reservaRecetaRepository = reservaRecetaRepository;
        this.detalleReservaRecetaRepository = detalleReservaRecetaRepository;
        this.stockSucursalRepository = stockSucursalRepository;
        this.medicamentoRepository = medicamentoRepository;
        this.sucursalRepository = sucursalRepository;
    }

    // ==========================================
    // 1. GESTIÓN DE MEDICAMENTOS (CATÁLOGO)
    // ==========================================

    public Medicamento crearMedicamento(
            String nombreComercial,
            String descripcionPresentacion,
            Double precioUnitario) {

        validarMedicamento(nombreComercial, descripcionPresentacion, precioUnitario);

        Medicamento nuevoMedicamento = new Medicamento();

        nuevoMedicamento.setNombreComercial(nombreComercial);
        nuevoMedicamento.setDescripcionPresentacion(descripcionPresentacion);
        nuevoMedicamento.setPrecioUnitario(precioUnitario);

        return medicamentoRepository.save(nuevoMedicamento);
    }

    public List<Medicamento> listarMedicamentos() {
        return medicamentoRepository.findAll();
    }

    public Medicamento obtenerMedicamentoPorId(Long idMedicamento) {

        if (idMedicamento == null) {
            throw new IllegalArgumentException(
                    "El ID del medicamento no puede ser nulo."
            );
        }

        return medicamentoRepository.findById(idMedicamento)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "El medicamento con ID "
                        + idMedicamento + " no existe."
                ));
    }

    private void validarMedicamento(String nombreComercial, String descripcionPresentacion,
            Double precioUnitario) {
        if (nombreComercial == null || nombreComercial.isBlank()) {
            throw new IllegalArgumentException(
                    "El nombre del medicamento no puede estar vacío."
            );
        }

        if (descripcionPresentacion == null
                || descripcionPresentacion.isBlank()) {

            throw new IllegalArgumentException(
                    "La descripción del medicamento no puede estar vacía."
            );
        }

        if (precioUnitario == null || !Double.isFinite(precioUnitario) || precioUnitario <= 0) {
            throw new IllegalArgumentException(
                    "El precio del medicamento debe ser mayor a 0."
            );
        }

        if (nombreComercial.length() > 255 || descripcionPresentacion.length() > 255) {
            throw new IllegalArgumentException("El nombre y la descripción admiten hasta 255 caracteres.");
        }
    }

    private Medicamento bloquearMedicamento(Long id) {
        return medicamentoRepository.buscarParaActualizacion(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "El medicamento con ID " + id + " no existe."));
    }

    @Transactional
    public Medicamento actualizarMedicamento(Long id, String nombreComercial,
            String descripcionPresentacion, Double precioUnitario) {
        Medicamento medicamento = bloquearMedicamento(id);
        validarMedicamento(nombreComercial, descripcionPresentacion, precioUnitario);
        medicamento.setNombreComercial(nombreComercial);
        medicamento.setDescripcionPresentacion(descripcionPresentacion);
        medicamento.setPrecioUnitario(precioUnitario);
        return medicamentoRepository.save(medicamento);
    }

    @Transactional
    public void eliminarMedicamento(Long id) {
        Medicamento medicamento = bloquearMedicamento(id);
        if (stockSucursalRepository.existsByMedicamento_IdMedicamento(id)
                || detalleReservaRecetaRepository.existsByMedicamento_IdMedicamento(id)) {
            throw new IllegalStateException("No se puede eliminar un medicamento con stock o reservas asociados.");
        }
        medicamentoRepository.delete(medicamento);
        medicamentoRepository.flush();
    }

    // ==========================================
    // 2. GESTIÓN DE SUCURSALES
    // ==========================================

    public Sucursal crearSucursal(
            String nombreSucursal,
            String ubicacion) {

        validarSucursal(nombreSucursal, ubicacion);
        if (sucursalRepository.existsByNombreSucursal(nombreSucursal)) {
            throw new IllegalStateException("Ya existe una sucursal con ese nombre.");
        }

        Sucursal nuevaSucursal = new Sucursal();

        nuevaSucursal.setNombreSucursal(nombreSucursal);
        nuevaSucursal.setUbicacion(ubicacion);

        return sucursalRepository.save(nuevaSucursal);
    }

    public List<Sucursal> listarSucursales() {
        return sucursalRepository.findAll();
    }

    public Sucursal obtenerSucursalPorId(Long idSucursal) {

        if (idSucursal == null) {
            throw new IllegalArgumentException(
                    "El ID de la sucursal no puede ser nulo."
            );
        }

        return sucursalRepository.findById(idSucursal)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "La sucursal con ID "
                        + idSucursal + " no existe."
                ));
    }

    private void validarSucursal(String nombreSucursal, String ubicacion) {
        if (nombreSucursal == null || nombreSucursal.isBlank()) {
            throw new IllegalArgumentException(
                    "El nombre de la sucursal no puede estar vacío."
            );
        }

        if (ubicacion == null || ubicacion.isBlank()) {
            throw new IllegalArgumentException(
                    "La ubicación de la sucursal no puede estar vacía."
            );
        }

        if (nombreSucursal.length() > 255 || ubicacion.length() > 255) {
            throw new IllegalArgumentException("El nombre y la ubicación admiten hasta 255 caracteres.");
        }
    }

    private Sucursal bloquearSucursal(Long id) {
        return sucursalRepository.buscarParaReserva(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "La sucursal con ID " + id + " no existe."));
    }

    @Transactional
    public Sucursal actualizarSucursal(Long id, String nombreSucursal, String ubicacion) {
        Sucursal sucursal = bloquearSucursal(id);
        validarSucursal(nombreSucursal, ubicacion);
        if (!sucursal.getNombreSucursal().equals(nombreSucursal)) {
            if (sucursalRepository.existsByNombreSucursal(nombreSucursal)) {
                throw new IllegalStateException("Ya existe una sucursal con ese nombre.");
            }
            // Las reservas conservan el nombre como referencia para dispensar.
            if (reservaRecetaRepository.existsByNombreSucursalDestino(sucursal.getNombreSucursal())) {
                throw new IllegalStateException("No se puede cambiar el nombre de una sucursal con reservas asociadas.");
            }
        }
        sucursal.setNombreSucursal(nombreSucursal);
        sucursal.setUbicacion(ubicacion);
        return sucursalRepository.save(sucursal);
    }

    @Transactional
    public void eliminarSucursal(Long id) {
        Sucursal sucursal = bloquearSucursal(id);
        if (stockSucursalRepository.existsBySucursal_IdSucursal(id)
                || reservaRecetaRepository.existsByNombreSucursalDestino(sucursal.getNombreSucursal())) {
            throw new IllegalStateException("No se puede eliminar una sucursal con stock o reservas asociados.");
        }
        sucursalRepository.delete(sucursal);
        sucursalRepository.flush();
    }

    // ==========================================
    // 3. GESTIÓN DE STOCK POR SUCURSAL
    // ==========================================

    @Transactional
    public StockSucursal agregarStockSucursal(
            Long idMedicamento,
            Long idSucursal,
            Integer cantidad) {

        if (idMedicamento == null || idSucursal == null) {
            throw new IllegalArgumentException(
                    "Los IDs de medicamento y sucursal son obligatorios."
            );
        }

        if (cantidad == null || cantidad <= 0) {
            throw new IllegalArgumentException(
                    "La cantidad debe ser mayor a 0."
            );
        }

        // Mismo orden de bloqueo de la sucursal que en el motor de reservas.
        Sucursal sucursal = bloquearSucursal(idSucursal);
        Medicamento medicamento = bloquearMedicamento(idMedicamento);

        return stockSucursalRepository
                .buscarParaReserva(idMedicamento, idSucursal)
                .map(stockExistente -> {

                    stockExistente.setCantidadDisponible(
                            stockExistente.getCantidadDisponible()
                            + cantidad
                    );

                    return stockSucursalRepository.save(stockExistente);
                })
                .orElseGet(() -> {

                    StockSucursal nuevoStock = new StockSucursal();

                    nuevoStock.setMedicamento(medicamento);
                    nuevoStock.setSucursal(sucursal);
                    nuevoStock.setCantidadDisponible(cantidad);
                    nuevoStock.setCantidadReservada(0);

                    return stockSucursalRepository.save(nuevoStock);
                });
    }

    public List<StockSucursal> listarStockPorSucursal(Long idSucursal) {

        obtenerSucursalPorId(idSucursal);

        return stockSucursalRepository
                .findBySucursalIdSucursal(idSucursal);
    }

    public StockSucursal obtenerStock(
            Long idMedicamento,
            Long idSucursal) {

        return stockSucursalRepository
                .findByMedicamentoIdMedicamentoAndSucursalIdSucursal(
                        idMedicamento,
                        idSucursal
                )
                .orElseThrow(() -> new IllegalArgumentException(
                        "No hay registro de stock para el medicamento "
                        + idMedicamento
                        + " en la sucursal "
                        + idSucursal
                ));
    }

    // ==========================================
    // 4. MOTOR DE RESERVAS (ASÍNCRONO / RECETAS)
    // ==========================================

    @Transactional
    public ReservaReceta verificarYReservarStock(
            ReservaRequestDTO request) {

        if (request.getIdReceta() == null) {
            throw new IllegalArgumentException(
                    "El ID de la receta no puede ser nulo."
            );
        }

        if (request.getIdSucursal() == null) {
            throw new IllegalArgumentException(
                    "El ID de la sucursal no puede ser nulo."
            );
        }

        if (request.getItems() == null
                || request.getItems().isEmpty()) {

            throw new IllegalArgumentException(
                    "La receta debe incluir medicamentos."
            );
        }

        // Bloquear antes de leer el nombre que se guardará en la reserva.
        Sucursal sucursal = bloquearSucursal(request.getIdSucursal());

        // 1. Agrupar cantidades por medicamento
        Map<Long, Integer> cantidades = new TreeMap<>();

        for (ReservaItemDTO item : request.getItems()) {

            if (item == null
                    || item.getIdMedicamento() == null
                    || item.getCantidad() == null
                    || item.getCantidad() <= 0) {

                throw new IllegalArgumentException(
                        "Medicamento o cantidad invalida."
                );
            }

            obtenerMedicamentoPorId(
                    item.getIdMedicamento()
            );

            cantidades.merge(
                    item.getIdMedicamento(),
                    item.getCantidad(),
                    Math::addExact
            );
        }

        // 2. Idempotencia: devolver una reserva existente
        var reservaExistente =
                reservaRecetaRepository.findByIdReceta(
                        request.getIdReceta()
                );

        if (reservaExistente.isPresent()) {
            return reservaExistente.get();
        }

        // 3. Verificar disponibilidad y bloquear registros
        Map<Long, StockSucursal> stocks = new TreeMap<>();

        for (var entrada : cantidades.entrySet()) {

            Long idMedicamento = entrada.getKey();
            Integer cantidad = entrada.getValue();

            StockSucursal stock = stockSucursalRepository
                    .buscarParaReserva(
                            idMedicamento,
                            request.getIdSucursal()
                    )
                    .orElseThrow(() ->
                        new ResponseStatusException(
                            HttpStatus.CONFLICT,
                            "SIN_STOCK"
                        )
                    );

            if (stock.getCantidadDisponible() < cantidad) {

                throw new ResponseStatusException(
                        HttpStatus.CONFLICT,
                        "SIN_STOCK"
                );
            }

            stocks.put(idMedicamento, stock);
        }

        // 4. Crear la cabecera de la reserva
        ReservaReceta reserva = new ReservaReceta();

        reserva.setIdReceta(
                request.getIdReceta()
        );

        reserva.setNombreSucursalDestino(
                sucursal.getNombreSucursal()
        );

        reserva.setFechaReservada(LocalDate.now());
        reserva.setEstadoReserva(EstadoReserva.RESERVADO);

        ReservaReceta reservaGuardada =
                reservaRecetaRepository.save(reserva);

        // 5. Actualizar stock y guardar detalles
        for (var entrada : cantidades.entrySet()) {

            Long idMedicamento = entrada.getKey();
            Integer cantidad = entrada.getValue();

            StockSucursal stock = stocks.get(idMedicamento);

            stock.setCantidadDisponible(
                    stock.getCantidadDisponible() - cantidad
            );

            stock.setCantidadReservada(
                    stock.getCantidadReservada() + cantidad
            );

            stockSucursalRepository.save(stock);

            DetalleReservaReceta detalle =
                    new DetalleReservaReceta();

            detalle.setReservaReceta(reservaGuardada);
            detalle.setMedicamento(stock.getMedicamento());
            detalle.setCantidadReservada(cantidad);

            detalleReservaRecetaRepository.save(detalle);
        }

        return reservaGuardada;
    }

    // ==========================================
    // 5. DISPENSACIÓN Y CANCELACIÓN
    // ==========================================

    @Transactional
    public ReservaReceta confirmarDispensacion(Long idReceta) {

        ReservaReceta reserva =
                reservaRecetaRepository.findByIdReceta(idReceta)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "No se encontró reserva para la receta "
                            + idReceta
                    ));

        if (reserva.getEstadoReserva() != EstadoReserva.RESERVADO) {

            throw new IllegalStateException(
                    "La reserva no puede ser dispensada porque "
                    + "se encuentra en estado: "
                    + reserva.getEstadoReserva()
            );
        }

        // Descontar definitivamente la cantidad reservada
        List<DetalleReservaReceta> detalles =
                detalleReservaRecetaRepository
                    .findByReservaReceta_IdReservaReceta(
                            reserva.getIdReservaReceta()
                    );

        Sucursal sucursal =
                sucursalRepository.findByNombreSucursal(
                        reserva.getNombreSucursalDestino()
                )
                .orElseThrow(() -> new IllegalArgumentException(
                        "Sucursal no encontrada: "
                        + reserva.getNombreSucursalDestino()
                ));

        for (DetalleReservaReceta detalle : detalles) {

            StockSucursal stock = stockSucursalRepository
                    .buscarParaReserva(
                            detalle.getMedicamento().getIdMedicamento(),
                            sucursal.getIdSucursal()
                    )
                    .orElseThrow();

            stock.setCantidadReservada(
                    stock.getCantidadReservada()
                    - detalle.getCantidadReservada()
            );

            stockSucursalRepository.save(stock);
        }

        reserva.setEstadoReserva(EstadoReserva.DISPENSADO);

        return reservaRecetaRepository.save(reserva);
    }

    public List<ReservaReceta> listarReservasRecetas() {
        return reservaRecetaRepository.findAll();
    }

    public ReservaReceta obtenerReservaPorIdReceta(Long idReceta) {

        return reservaRecetaRepository.findByIdReceta(idReceta)
                .orElseThrow(() -> new IllegalArgumentException(
                        "No existe reserva para la receta ID "
                        + idReceta
                ));
    }

    public List<DetalleReservaReceta> obtenerDetallesReserva(
            Long idReservaReceta) {

        return detalleReservaRecetaRepository
                .findByReservaReceta_IdReservaReceta(
                        idReservaReceta
                );
    }
}
