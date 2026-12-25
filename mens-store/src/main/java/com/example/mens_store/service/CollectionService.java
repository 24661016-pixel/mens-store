package com.example.mens_store.service;

import com.example.mens_store.dto.ItemInput;
import com.example.mens_store.entity.*;
import com.example.mens_store.model.Product;
import com.example.mens_store.repository.ItemJpaRepository;
import jakarta.persistence.EntityManager;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;

@Service
@Transactional(readOnly=true)
public class CollectionService {
    private final ItemJpaRepository items;
    private final EntityManager db;
    public CollectionService(ItemJpaRepository items, EntityManager db){
        this.items=items;
        this.db=db;
    }

    public Page<Product> browse(boolean admin, String q, Integer group, Long min, Long max, String order, int page) {
        Sort sort=switch(order==null?"":order){
            case "gia-tang" -> Sort.by("price");
            case "gia-giam" -> Sort.by("price").descending();
            case "ten" -> Sort.by("name");
            case "noi-bat" -> Sort.by("featured").descending();
            default -> Sort.by("id").descending();
        };
        String term=q==null?"":q.strip();
        if(term.length()>100) term=term.substring(0,100);
        term=term.replace("!","!!").replace("%","!%").replace("_","!_");
        Pageable paging=PageRequest.of(Math.max(0,Math.min(page,100000)),12,sort.and(Sort.by("id").descending()));
        return items.browse(admin,group,min,max,term,paging).map(CatalogItem::view);
    }
    public List<Product> related(int category,int id){
        var related=items.findTop4ByCategoryIdAndActiveTrueAndIdNotOrderByFeaturedDescIdDesc(category,id)
            .stream().map(CatalogItem::view).toList();
        if(!related.isEmpty()) return related;
        return browse(false,"",null,null,null,"noi-bat",0).stream().filter(p->p.id()!=id).limit(4).toList();
    }
    private CatalogItem load(int id) {
        return items.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Không tìm thấy sản phẩm."));
    }
    public Product one(int id){ return load(id).view(); }

    @Transactional
    public Product save(Integer id, ItemInput input){
        var category=db.find(CatalogGroup.class,input.categoryId());
        if(category==null) throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Danh mục không tồn tại.");
        var item=id==null?new CatalogItem():load(id);
        // Quantities are adjusted exclusively through the existing stock and size workflow.
        item.setDetails(input,category);
        return items.saveAndFlush(item).view();
    }
    @Transactional
    public void remove(int id){ load(id).archive(); }
}
