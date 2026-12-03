package com.swe307.project3;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
public class EmployeeController {

    private final EmployeeRepository employees;
    private final SparkExpenseClient spark;
    private final HdfsImageService hdfs;

    public EmployeeController(EmployeeRepository employees, SparkExpenseClient spark, HdfsImageService hdfs) {
        this.employees = employees;
        this.spark = spark;
        this.hdfs = hdfs;
    }

    /** Ana sayfa: tum personel + Spark'tan gelen toplam harcama. ?name=scott ile arama. */
    @GetMapping("/")
    public String index(@RequestParam(required = false) String name, Model model) {
        List<Employee> list = (name == null || name.isBlank())
                ? employees.findAll()
                : employees.findByName(name);
        model.addAttribute("employees", list);
        model.addAttribute("totals", spark.totals());
        model.addAttribute("name", name);
        return "index";
    }

    /** Tek personel: bilgiler + toplam + son harcamalar (hepsi Spark'tan). */
    @GetMapping("/employee/{empno}")
    public String detail(@PathVariable int empno, Model model) {
        Employee e = employees.findById(empno);
        if (e == null) {
            return "redirect:/";
        }
        model.addAttribute("e", e);
        model.addAttribute("detail", spark.detail(empno));
        return "employee";
    }

    /** Ana sayfadaki "anlik toplam" kolonu bunu birkac saniyede bir cagirir. */
    @GetMapping("/api/totals")
    @ResponseBody
    public Map<String, SparkExpenseClient.UserTotal> totals() {
        return spark.totals();
    }

    /** Fotograf HDFS'ten okunur. */
    @GetMapping("/images/{fileName:.+}")
    public ResponseEntity<byte[]> image(@PathVariable String fileName) {
        byte[] data = hdfs.read(fileName);
        if (data == null) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).build();
        }
        return ResponseEntity.ok().cacheControl(org.springframework.http.CacheControl.maxAge(java.time.Duration.ofMinutes(10))).contentType(MediaType.IMAGE_JPEG).body(data);
    }

    /** Yeni fotograf HDFS'e yazilir (personelin img adiyla). */
    @PostMapping("/employee/{empno}/image")
    public String upload(@PathVariable int empno, @RequestParam("file") MultipartFile file,
                         RedirectAttributes flash) {
        Employee e = employees.findById(empno);
        if (e == null || file.isEmpty()) {
            flash.addFlashAttribute("msg", "Dosya secilmedi.");
            return "redirect:/employee/" + empno;
        }
        try {
            hdfs.write(e.img(), file.getBytes());
            flash.addFlashAttribute("msg", "Fotograf HDFS'e yuklendi: " + e.img());
        } catch (Exception ex) {
            flash.addFlashAttribute("msg", "Yukleme hatasi: " + ex.getMessage());
        }
        return "redirect:/employee/" + empno;
    }
}
