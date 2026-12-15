package hu.budgetflix.api.repository;

import hu.budgetflix.api.model.entity.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MovieRepository extends JpaRepository<Movie,Long> {

    @Modifying
    @Query("update Movie m set m.streamable = true where m.id = :id and m.streamable = false")
    int markStreamable(@Param("id") Long id);
}
