import java.io.BufferedReader;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.concurrent.CyclicBarrier;

/* Enumeración de tipos de mensajes utilizados por los componentes del sistema. */
enum TipoMensaje {
    INICIO,
    FIN,
    CORREO
}

/* Clase principal que agrupa las estructuras (buzones) y las clases de hilo usadas
   en la simulación. Contiene el método main que inicializa y coordina los hilos. */
public class App extends Thread {
    public static Integer num_cliente_emisor;
    public static Integer cant_mensajes_cliente;
    public static Integer num_filtros_spam;
    public static Integer num_servidores_entrega;
    public static Integer cap_max_buzon_entrada;
    public static Integer cap_max_buzon_entrega;
    
    @SuppressWarnings("CallToPrintStackTrace")
    public static void main(String[] args) {
    String inputFilePath = "Entry.txt";
    System.out.println("INFO: Leyendo archivo de entrada: " + inputFilePath);
        Path path = Paths.get(inputFilePath);
        
        try (BufferedReader reader = java.nio.file.Files.newBufferedReader(path)) {
            num_cliente_emisor = readInt(reader);
            cant_mensajes_cliente = readInt(reader);
            num_filtros_spam = readInt(reader);
            num_servidores_entrega = readInt(reader);
            cap_max_buzon_entrada = readInt(reader);
            cap_max_buzon_entrega = readInt(reader);

            System.out.println();
            System.out.println("CONFIGURACIÓN DEL SISTEMA:");
            System.out.println("  - número_clientes_emisores=" + num_cliente_emisor);
            System.out.println("  - mensajes_por_cliente=" + cant_mensajes_cliente);
            System.out.println("  - numero_filtros_spam=" + num_filtros_spam);
            System.out.println("  - numero_servidores_entrega=" + num_servidores_entrega);
            System.out.println("  - capacidad_max_buzon_entrada=" + cap_max_buzon_entrada);
            System.out.println("  - capacidad_max_buzon_entrega=" + cap_max_buzon_entrega);
            System.out.println();

            
            CyclicBarrier inicioBarrier = new CyclicBarrier(num_cliente_emisor);
            
            BuzonEntrada buzonEntrada = new BuzonEntrada(cap_max_buzon_entrada);
            BuzonCuarentena buzonCuarentena = new BuzonCuarentena();
            BuzonEntrega buzonEntrega = new BuzonEntrega(cap_max_buzon_entrega, num_servidores_entrega);
            
            ManejadorCuarentena manejador = new ManejadorCuarentena(buzonCuarentena, buzonEntrega);
            manejador.start();
            
            Thread[] hilos_clientes = new Thread[num_cliente_emisor];
            for (int i = 0; i < hilos_clientes.length; i++) {
                hilos_clientes[i] = new ClienteEmisor(i, cant_mensajes_cliente, buzonEntrada, inicioBarrier);
                hilos_clientes[i].start();
            }

            
            Thread[] hilos_filtros = new Thread[num_filtros_spam];
            for (int i = 0; i < hilos_filtros.length; i++) {
                hilos_filtros[i] = new FiltroSpam(i, buzonEntrada, buzonCuarentena, buzonEntrega, num_cliente_emisor);
                hilos_filtros[i].start();
            }

            
            Thread[] hilos_servidores = new Thread[num_servidores_entrega];
            for (int i = 0; i < hilos_servidores.length; i++) {
                hilos_servidores[i] = new ServidorEntrega(i, buzonEntrega);
                hilos_servidores[i].start();
            }

            
            for (Thread hilos_cliente : hilos_clientes) {
                hilos_cliente.join();
            }
            System.out.println("LOG: todos_clientes_finalizados=true");

            
            for (Thread hilos_filtro : hilos_filtros) {
                hilos_filtro.join(5000); 
                if (hilos_filtro.isAlive()) {
                    hilos_filtro.interrupt();
                    try { hilos_filtro.join(2000); } catch (InterruptedException ignored) {}
                    System.out.println("LOG: filtro_forzado_a_finalizar=" + hilos_filtro.getName());
                }
            }
            System.out.println("LOG: todos_filtros_finalizados=true");

        
            manejador.join(5000);
            if (manejador.isAlive()) {
                manejador.interrupt();
                try { manejador.join(2000); } catch (InterruptedException ignored) {}
                System.out.println("LOG: manejador_cuarentena_forzado_a_finalizar=true");
            } else {
                System.out.println("LOG: manejador_cuarentena_finalizado=true");
            }

            
            for (Thread hilos_servidore : hilos_servidores) {
                hilos_servidore.join(5000);
                if (hilos_servidore.isAlive()) {
                    hilos_servidore.interrupt();
                    try { hilos_servidore.join(2000); } catch (InterruptedException ignored) {}
                    System.out.println("LOG: servidor_forzado_a_finalizar=" + hilos_servidore.getName());
                }
            }
            System.out.println("LOG: todos_servidores_finalizados=true");

            System.out.println("RESULTADO: ejecucion_completada=OK");
        } catch (Exception e) {
            System.err.println("Error: " + e.getMessage());
            e.printStackTrace();
        }
    }

    private static Integer readInt(BufferedReader reader) throws java.io.IOException {
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.trim().isEmpty()) {
                continue;
            }
            String trimmed = line.trim();
            try {
                return Integer.valueOf(trimmed);
            } catch (NumberFormatException nfe) {
                throw new NumberFormatException("No se pudo parsear entero desde: '" + line + "'");
            }
        }
        throw new java.io.IOException("Archivo de entrada incompleto");
    }

    /**
     * Representa un mensaje que circula por el sistema.
     * Contiene identificador, indicación de spam, tipo y tiempo en cuarentena.
     */
    public static class Mensaje {
        private String id;
        private boolean esSpam;
        private TipoMensaje tipo;
        private int tiempoCuarentena;

        public Mensaje(TipoMensaje tipo, String idCliente) {
            this.tipo = tipo;
            this.id = idCliente;
            this.esSpam = false;
            this.tiempoCuarentena = 0;
        }

        public Mensaje(String id, boolean esSpam) {
            this.tipo = TipoMensaje.CORREO;
            this.id = id;
            this.esSpam = esSpam;
            this.tiempoCuarentena = 0;
        }

        public String getId() { return id; }
        public boolean isEsSpam() { return esSpam; }
        public TipoMensaje getTipo() { return tipo; }
        public int getTiempoCuarentena() { return tiempoCuarentena; }
        public void setTiempoCuarentena(int tiempo) { this.tiempoCuarentena = tiempo; }
    }

    /**
     * Buzón de entrada usado por los clientes emisores y consumido por los filtros.
     * Implementa bloqueo con wait()/notifyAll() para productores/consumidores.
     */
    public static class BuzonEntrada {
        private ArrayList<Mensaje> mensajes;
        private int capacidadMaxima;

        public BuzonEntrada(int capacidadMaxima) {
            this.capacidadMaxima = capacidadMaxima;
            this.mensajes = new ArrayList<>();
        }

        public synchronized void depositar(Mensaje m) throws InterruptedException {
            while (mensajes.size() >= capacidadMaxima) {
                System.out.println("[Buzón Entrega]: lleno - esperando espacio... (" 
                   + Math.min(mensajes.size(), capacidadMaxima) + "/" 
                   + capacidadMaxima + ")");
                wait();
            }
            mensajes.add(m);
            System.out.println("[Buzón Entrada]: depositado " + m.getId() + " (" + mensajes.size() + "/" + capacidadMaxima + ")");
            notifyAll();
        }

        public synchronized Mensaje extraer() throws InterruptedException {
            while (mensajes.isEmpty()) {
                wait(1000);
            }
            Mensaje m = mensajes.remove(0);
            System.out.println("[Buzón Entrada]: extraído " + m.getId() + " (" + mensajes.size() + "/" + capacidadMaxima + ")");
            notifyAll();
            return m;
        }

        public synchronized boolean estaVacio() {
            return mensajes.isEmpty();
        }

        public synchronized int getTamanio() {
            return mensajes.size();
        }
    }

    /**
     * Buzón de cuarentena que almacena temporalmente mensajes marcados como spam.
     * Permite marcar fin y notificar al manejador de cuarentena.
     */
    public static class BuzonCuarentena {
        private ArrayList<Mensaje> mensajes;
        private boolean finRecibido = false;

        public BuzonCuarentena() {
            this.mensajes = new ArrayList<>();
        }

        public synchronized void depositar(Mensaje m) {
            mensajes.add(m);
            System.out.println("[Buzón Cuarentena]: depositado " + m.getId() + " (tiempo=" + m.getTiempoCuarentena() + ")");
            notifyAll();
        }

        public synchronized ArrayList<Mensaje> obtenerMensajes() {
            return new ArrayList<>(mensajes);
        }

        public synchronized void removerMensaje(Mensaje m) {
            mensajes.remove(m);
        }

        public synchronized boolean estaVacio() {
            return mensajes.isEmpty();
        }

        public synchronized void marcarFin() {
            finRecibido = true;
            notifyAll();
        }

        public synchronized boolean finRecibido() {
            return finRecibido;
        }
    }

    /**
     * Buzón de entrega consumido por los servidores.
     * Implementa espera con wait()/notifyAll() y permite enviar mensajes FIN prioritarios.
     */
    public static class BuzonEntrega {
        private ArrayList<Mensaje> mensajes;
        private int capacidadMaxima;
        private int numServidores;
        private boolean finEnviado = false;

        public BuzonEntrega(int capacidadMaxima, int numServidores) {
            this.capacidadMaxima = capacidadMaxima;
            this.numServidores = numServidores;
            this.mensajes = new ArrayList<>();
        }

        public synchronized void depositar(Mensaje m) throws InterruptedException {
            while (mensajes.size() >= capacidadMaxima) {
                System.out.println("[Buzón Entrega]: lleno - esperando espacio... (" 
                   + Math.min(mensajes.size(), capacidadMaxima) + "/" 
                   + capacidadMaxima + ")");
                wait();
            }
            mensajes.add(m);
            System.out.println("[Buzón Entrega]: depositado " + m.getId());
        }

        public synchronized Mensaje extraer() throws InterruptedException {
            while (mensajes.isEmpty() && !finEnviado) {
                wait(1000);
            }
            
            if (mensajes.isEmpty() && finEnviado) {
                return null;
            }
            
            Mensaje m = mensajes.remove(0);
            System.out.println("[Buzón Entrega]: extraído " + m.getId());
            notifyAll();
            return m;
        }

      
        public synchronized void enviarFinATodos() {
            if (!finEnviado) {
                finEnviado = true;
                for (int i = 0; i < numServidores; i++) {
                    Mensaje fin = new Mensaje(TipoMensaje.FIN, "FIN-SISTEMA-" + i);
                    mensajes.add(fin);
                }
                System.out.println("[Buzón Entrega]: se enviaron FIN a " + numServidores + " servidores");
                notifyAll();
            }
        }

        public synchronized boolean estaVacio() {
            return mensajes.isEmpty();
        }
    }

    /**
     * Hilo encargado de procesar periódicamente los mensajes en cuarentena
     * y decidir si son descartados o movidos al buzón de entrega.
     */
    public static class ManejadorCuarentena extends Thread {
        private BuzonCuarentena buzonCuarentena;
        private BuzonEntrega buzonEntrega;

        public ManejadorCuarentena(BuzonCuarentena cuarentena, BuzonEntrega entrega) {
            this.buzonCuarentena = cuarentena;
            this.buzonEntrega = entrega;
        }

        @Override
        public void run() {
            try {
                while (true) {
                    if (Thread.interrupted()) {
                        System.out.println("[Cuarentena]: manejador interrumpido - finalizando forzadamente.");
                        break;
                    }
                    synchronized(buzonCuarentena) {
                        while (buzonCuarentena.estaVacio() && !buzonCuarentena.finRecibido()) {
                            buzonCuarentena.wait(1000);
                        }
                        
                        if (buzonCuarentena.finRecibido() && buzonCuarentena.estaVacio()) {
                            System.out.println("[Cuarentena]: manejador finalizado");
                            break;
                        }
                    }

                    ArrayList<Mensaje> mensajes = buzonCuarentena.obtenerMensajes();
                    ArrayList<Mensaje> aRemover = new ArrayList<>();

                    for (Mensaje m : mensajes) {
                        int nuevoTiempo = m.getTiempoCuarentena() - 1;
                        m.setTiempoCuarentena(nuevoTiempo);

                        int numAleatorio = (int)(Math.random() * 21) + 1;

                        if (numAleatorio % 7 == 0) {
                            System.out.println("[Cuarentena]: mensaje " + m.getId() + " descartado (malicioso)");
                            aRemover.add(m);
                        } else if (nuevoTiempo <= 0) {
                            System.out.println("[Cuarentena]: mensaje " + m.getId() + " aprobado (tiempo agotado)");
                            buzonEntrega.depositar(m);
                            aRemover.add(m);
                        }
                    }

                    for (Mensaje m : aRemover) {
                        buzonCuarentena.removerMensaje(m);
                    }
                }
            } catch (InterruptedException e) {
                System.out.println("[Cuarentena]: manejador interrumpido - finalizando.");
                Thread.currentThread().interrupt();
                return;
            }
        }
    }

    /*
     * Componente que consume mensajes del buzón de entrada, aplica detección de spam
     * y redirige mensajes a cuarentena o al buzón de entrega según corresponda.
     * Gestiona la señalización de fin de sistema de forma coordinada entre filtros.
     */
    public static class FiltroSpam extends Thread {
        private int idFiltro;
        private BuzonEntrada buzonEntrada;
        private BuzonCuarentena buzonCuarentena;
        private BuzonEntrega buzonEntrega;
        private static int contadorInicio = 0;
        private static int contadorFin = 0;
        private static boolean finEnviadoPorFiltro = false;
        private static final Object lock = new Object();
        private int numClientesEsperados;

        public FiltroSpam(int id, BuzonEntrada entrada, BuzonCuarentena cuarentena, 
                         BuzonEntrega entrega, int numClientes) {
            this.idFiltro = id;
            this.buzonEntrada = entrada;
            this.buzonCuarentena = cuarentena;
            this.buzonEntrega = entrega;
            this.numClientesEsperados = numClientes;
        }

        @Override
        public void run() {
            try {
                boolean todosClientesTerminaron = false;

                while (true) {
                    Mensaje m = buzonEntrada.extraer();

                    if (m.getTipo() == TipoMensaje.INICIO) {
                        synchronized(lock) {
                            contadorInicio++;
                            System.out.println("[Filtro " + idFiltro + "]: recibió INICIO (" + contadorInicio + "/" + numClientesEsperados + ")");
                        }
                        
                        buzonEntrega.depositar(m);
                    } else if (m.getTipo() == TipoMensaje.FIN) {
                        synchronized(lock) {
                            contadorFin++;
                            System.out.println("[Filtro " + idFiltro + "]: recibió FIN (" + contadorFin + "/" + numClientesEsperados + ")");
                            if (contadorFin == numClientesEsperados) {
                                todosClientesTerminaron = true;
                            }
                        }
                    } else if (m.getTipo() == TipoMensaje.CORREO) {
                        if (m.isEsSpam()) {
                            int tiempo = 10000 + (int)(Math.random() * 10001);
                            m.setTiempoCuarentena(tiempo);
                            System.out.println("[Filtro " + idFiltro + "]: detectó SPAM en " + m.getId() + " (tiempo cuarentena: " + tiempo + ")");
                            buzonCuarentena.depositar(m);
                        } else {
                            System.out.println("[Filtro " + idFiltro + "]: mensaje válido " + m.getId());
                            buzonEntrega.depositar(m);
                        }
                    }

                    
                    if (todosClientesTerminaron) {
                        synchronized(lock) {
                            if (contadorFin == numClientesEsperados && 
                                buzonEntrada.estaVacio() && 
                                buzonCuarentena.estaVacio() && 
                                !finEnviadoPorFiltro) {
                                
                                buzonEntrega.enviarFinATodos();
                                buzonCuarentena.marcarFin();
                                finEnviadoPorFiltro = true;
                                System.out.println("[Filtro " + idFiltro + "]: FIN final enviado");
                            }
                        }
                        
                        synchronized(lock) {
                            if (finEnviadoPorFiltro) {
                                System.out.println("[Filtro " + idFiltro + "]: finalizado");
                                break;
                            }
                        }
                    } System.out.println("[Filtro " + idFiltro + "]: finalizó ejecución normalmente.");
                }
            } catch (InterruptedException e) {
                
                System.out.println("[Filtro " + idFiltro + "]: interrumpido - finalizando.");
                Thread.currentThread().interrupt(); 
                return; 
            }
        }
    }

    
  
    public static class ClienteEmisor extends Thread {
        private int idCliente;
        private int numMensajes;
        private BuzonEntrada buzonEntrada;
        private CyclicBarrier barrier;

        public ClienteEmisor(int id, int numMensajes, BuzonEntrada buzon, CyclicBarrier barrier) {
            this.idCliente = id;
            this.numMensajes = numMensajes;
            this.buzonEntrada = buzon;
            this.barrier = barrier;
        }

        @Override
        public void run() {
            try {
                
                Mensaje inicio = new Mensaje(TipoMensaje.INICIO, "Cliente-" + idCliente);
                buzonEntrada.depositar(inicio);
                System.out.println("[Cliente " + idCliente + "]: iniciado, esperando a otros clientes...");

                
                barrier.await();
                System.out.println("[Cliente " + idCliente + "]: comenzando a generar mensajes");

                
                for (int i = 0; i < numMensajes; i++) {
                    String id = "Cliente-" + idCliente + "-Msg-" + i;
                    boolean esSpam = Math.random() < 0.5;
                    Mensaje correo = new Mensaje(id, esSpam);
                    buzonEntrada.depositar(correo);
                    System.out.println("[Cliente " + idCliente + "]: produjo el Mensaje " + id);
                    Thread.sleep(10);
                }

                
                Mensaje fin = new Mensaje(TipoMensaje.FIN, "Cliente-" + idCliente);
                buzonEntrada.depositar(fin);
                System.out.println("[Cliente " + idCliente + "]: finalizado");

            } catch (Exception e) {
            if (e instanceof InterruptedException) {
                System.out.println("[Cliente " + idCliente + "]: interrumpido - finalizando.");
                Thread.currentThread().interrupt();
                return;
            } else {
                e.printStackTrace();
            }
        }
        }
    }

    
    public static class ServidorEntrega extends Thread {
        private int idServidor;
        private BuzonEntrega buzonEntrega;
        private boolean iniciado = false;

        public ServidorEntrega(int id, BuzonEntrega buzon) {
            this.idServidor = id;
            this.buzonEntrega = buzon;
        }

        @Override
        public void run() {
            try {
                while (true) {
                    if (Thread.interrupted()) {
                        System.out.println("[Servidor " + idServidor + "]: interrumpido - finalizando forzadamente.");
                        break;
                    }
                    Mensaje m = buzonEntrega.extraer();

                    if (m == null) {
                        System.out.println("[Servidor " + idServidor + "]: finalizado");
                        break;
                    }

                    
                    if (m.getTipo() == TipoMensaje.INICIO) {
                        iniciado = true;
                        System.out.println("[Servidor " + idServidor + "]: INICIADO (recibió mensaje INICIO)");
                        continue;
                    }

                    
                    if (m.getTipo() == TipoMensaje.FIN) {
                        System.out.println("[Servidor " + idServidor + "]: recibió FIN - finalizando");
                        break;
                    }

                    
                    if (!iniciado) {
                        System.out.println("[Servidor " + idServidor + "]: procesando " + m.getId());
                    }

                    int tiempoProceso = 50 + (int)(Math.random() * 100);
                    Thread.sleep(tiempoProceso);
                    System.out.println("[Servidor " + idServidor + "]: procesó " + m.getId() + " (tiempo: " + tiempoProceso + " ms)");
                }
            } catch (InterruptedException e) {
                System.out.println("[Servidor " + idServidor + "]: interrumpido - finalizando.");
                Thread.currentThread().interrupt();
                return;
            }
        }
    }
}