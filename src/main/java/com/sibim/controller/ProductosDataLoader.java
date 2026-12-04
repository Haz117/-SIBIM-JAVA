package com.sibim.controller;

import com.sibim.model.Producto;
import com.sibim.repository.ProductoFiltro;
import com.sibim.repository.ProductoRepository;
import com.sibim.service.ProductoService;
import com.sibim.util.AppExecutor;
import javafx.concurrent.Task;

import java.util.List;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Executes the two background Task&lt;Void&gt; blocks extracted from
 * ProductosController: a full loadData() (fetches stats + resguardantes)
 * and a lighter loadPage() (page + count only).
 * Package-private; only used by ProductosController.
 */
class ProductosDataLoader {

    /** Carries the full result of a loadData() call. */
    record LoadDataResult(
            List<Producto> pageData,
            int count,
            ProductoRepository.InventarioStats stats,
            List<String> resguardantes,
            ProductoRepository.Pendientes pendientes,
            Set<String> enResguardo) {}

    /** Carries the result of a loadPage() call.
     *  @param pendientes the numbers of the tabs; null when they were not counted again
     *  @param enResguardo the bienes of the page in a resguardo in force; null when unknown */
    record LoadPageResult(List<Producto> page, int count, ProductoRepository.Pendientes pendientes, Set<String> enResguardo) {}

    private final ProductoService productoService;

    ProductosDataLoader(ProductoService productoService) {
        this.productoService = productoService;
    }

    /** The bienes of the page in a resguardo in force; null when that can't be known. A failure
     *  here must not leave the list empty: the cell then just doesn't say it. */
    private Set<String> enResguardo(List<Producto> page) {
        try {
            return productoService.enResguardoVigente(page.stream().map(Producto::getId).toList());
        } catch (Exception e) {
            return null;
        }
    }

    /** The numbers of the tabs; null if they could not be read (the tabs then keep the last ones). */
    private ProductoRepository.Pendientes pendientes(ProductoFiltro f) {
        try {
            return productoService.contarPendientes(f);
        } catch (Exception e) {
            return null;
        }
    }

    /** Builds and submits the full-load Task: the page, its count, the numbers of the tabs,
     *  the summary cards and the resguardantes of the filter. */
    void loadData(ProductoFiltro f, int pageSize, int offset,
                  Consumer<LoadDataResult> onSuccess, Consumer<Throwable> onFailure) {
        Task<LoadDataResult> task = new Task<>() {
            @Override protected LoadDataResult call() throws Exception {
                List<String> resguardantes = productoService.getResguardantes();
                int count = productoService.countFiltrado(f);
                List<Producto> pageData = productoService.getPaginated(f, pageSize, offset);
                ProductoRepository.InventarioStats stats = productoService.getStats();
                return new LoadDataResult(pageData, count, stats, resguardantes, pendientes(f), enResguardo(pageData));
            }
            @Override protected void succeeded() { onSuccess.accept(getValue()); }
            @Override protected void failed()    { onFailure.accept(getException()); }
        };
        AppExecutor.submit(task);
    }

    /** Builds and submits a page-only Task (no stats, no resguardantes).
     *  @param contar whether the numbers of the tabs are counted again (a filter changed) */
    void loadPage(ProductoFiltro f, int pageSize, int offset, boolean contar,
                  Consumer<LoadPageResult> onSuccess, Consumer<Throwable> onFailure) {
        Task<LoadPageResult> task = new Task<>() {
            @Override protected LoadPageResult call() throws Exception {
                List<Producto> page = productoService.getPaginated(f, pageSize, offset);
                int count = productoService.countFiltrado(f);
                return new LoadPageResult(page, count, contar ? pendientes(f) : null, enResguardo(page));
            }
            @Override protected void succeeded() { onSuccess.accept(getValue()); }
            @Override protected void failed()    { onFailure.accept(getException()); }
        };
        AppExecutor.submit(task);
    }
}
