package com.example.mens_store.service;

import com.example.mens_store.model.Product;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;

/** Search only the active, category-scoped list already sorted by ShopRepository. */
public final class ProductSearch {
    private ProductSearch() {}
    private static final Pattern MARKS=Pattern.compile("\\p{M}+");
    private static final Pattern SPACE=Pattern.compile("[\\s\\p{Z}]+");
    private static String fold(String value){
        String lower=Objects.toString(value,"").toLowerCase(Locale.ROOT).replace('đ','d');
        return SPACE.matcher(MARKS.matcher(Normalizer.normalize(lower,Normalizer.Form.NFD))
                .replaceAll("")).replaceAll(" ").trim();
    }
    /** V14 uses 12 products per page. Match before slicing so the total includes later pages. */
    public static Page<Product> page(List<Product> choices,String term,Long min,Long max,String order,int page){
        var candidates=choices.stream()
                .filter(p -> (min==null || p.price()>=min) && (max==null || p.price()<=max));
        // ShopRepository already handles name, price and featured order.
        if("moi".equals(order))candidates=candidates.sorted(Comparator.comparingInt(Product::id).reversed());
        var found=filter(candidates.toList(),term);
        int size=12;
        int index=Math.max(0,Math.min(page,(found.size()-1)/size));
        int start=index*size;
        return new PageImpl<>(found.subList(start,Math.min(start+size,found.size())),
                PageRequest.of(index,size),found.size());
    }
    public static List<Product> filter(List<Product> products,String query){
        String key=fold(query);
        if(key.isEmpty())return products;
        String code=key.replace(" ","").replace("-","");
        String[] words=key.split(" ");
        var direct=new ArrayList<Product>();
        var descriptions=new ArrayList<Product>();
        for(Product p:products){
            String sku=fold(p.sku());
            String group=fold(p.categoryName());
            if(group.equals("so mi"))group="ao so mi";
            String fields=sku+" "+fold(p.name())+" "+group;
            boolean match=!code.isEmpty() && sku.replace("-","").replace(" ","").contains(code);
            if(!match){
                match=true;
                for(String word:words)if(!fields.contains(word)){match=false;break;}
            }
            if(match)direct.add(p);
            else if(direct.isEmpty() && fold(p.description()).contains(key))descriptions.add(p);
        }
        // Keep description searches (materials, fit) without mixing in outfit suggestions.
        return direct.isEmpty()?descriptions:direct;
    }
}
