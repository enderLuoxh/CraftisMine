import java.net.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import javax.tools.*;

/** Source launcher. Class bytes exist only in this JVM. No output directory or JAR task. */
class Verify {
    public static void main(String[] args) throws Exception {
        Path root = Path.of(args[0]);
        String cp = System.getenv("CM_VERIFY_LIBS");
        var compiler = ToolProvider.getSystemJavaCompiler();
        var memory = new HashMap<String,ByteArrayOutputStream>();
        try (var fm = compiler.getStandardFileManager(null,null,null);
             var paths = Files.walk(root.resolve("src"))) {
            var sources = fm.getJavaFileObjectsFromPaths(paths.filter(p -> p.toString().endsWith(".java")).toList());
            var sink = new ForwardingJavaFileManager<StandardJavaFileManager>(fm) {
                @Override public JavaFileObject getJavaFileForOutput(Location where,String name,
                        JavaFileObject.Kind kind,FileObject sibling) {
                    return new SimpleJavaFileObject(URI.create("mem:///"+name.replace('.','/')+".class"),kind) {
                        public OutputStream openOutputStream() {
                            var bytes = new ByteArrayOutputStream();
                            memory.put(name,bytes);
                            return bytes;
                        }
                    };
                }
            };
            var options = List.of("--release","25","-encoding","UTF-8","-proc:none","-classpath",cp);
            if (!compiler.getTask(null,sink,null,options,null,sources).call()) throw new AssertionError("compile");
        }
        System.out.println("Compiled in memory: "+memory.size());
        var urls = new ArrayList<URL>();
        for (String path : cp.split(";")) urls.add(Path.of(path).toUri().toURL());
        try (var loader = new URLClassLoader(urls.toArray(URL[]::new)) {
            protected Class<?> findClass(String name) throws ClassNotFoundException {
                var bytes = memory.get(name);
                if (bytes==null) return super.findClass(name);
                return defineClass(name,bytes.toByteArray(),0,bytes.size());
            }
        }) {
            loader.setDefaultAssertionStatus(true);
            Thread.currentThread().setContextClassLoader(loader);
            var suite = loader.loadClass("cn.craftismine.paper.Regression");
            suite.getMethod("run",Path.class).invoke(null,root.resolve("src/main/resources"));
        }
    }
}
